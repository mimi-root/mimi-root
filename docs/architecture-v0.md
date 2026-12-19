# 自研 root — 用户态层设计 v0

范围：daemon（orootd）、su 客户端、二者之间的 IPC，以及给 App 侧权力管理留的接口。
不包含：注入层、内核层、SELinux 策略、App 界面/数据库实现。

v0 的目标是在**已经能拿到 root 的环境**里跑通：daemon 由一个人工启动的 root shell 拉起，
普通 uid（如 adb shell 的 2000）通过 su 拿到 root 凭据并执行命令。v0 不安装到系统、不改 boot、
不挂载任何分区，所有文件放在 `/data/local/tmp/oroot/` 下，随时可删。

## 1. 进程模型与信任边界

```
  App 侧（你负责）            orootd（uid 0，root）              su 客户端（任意 uid）
  ┌──────────────┐  manager   ┌───────────────────┐  exec      ┌─────────────────┐
  │ 权限管理界面 │◄──────────►│ 请求 → 判定 → 派生 │◄──────────►│ 传 argv 和 stdio │
  │ 策略持久化   │   socket   │ 凭证下降 → exec    │  socket    │ 等退出码 / 转发信号│
  └──────────────┘            └───────────────────┘            └─────────────────┘
```

信任规则：

- 客户端一侧**完全不可信**。客户端上报的 uid、pid、包名都不采用。
  身份一律由 daemon 通过 `SO_PEERCRED` 取得凭据，再读 `/proc/<pid>` 补全
  cmdline / exe / starttime（`/proc/<pid>/stat` 第 22 字段，用于防 pid 复用）。
  `/proc` 读不全时标 `complete=false`，内置策略默认拒绝。
- daemon 从不把客户端传进来的 fd 用于自身 I/O，只当作子进程的 stdio。
- 只有 "manager" 角色能回答判定。识别方式：SO_PEERCRED 的 uid 必须等于配置里的 manager uid，
  并且握手包里带签名证书 sha256（由 App 侧在引导阶段写入配置）。任一不符直接断开。
- 没有 manager 连接时回落 v0 静态策略文件；再没有就拒绝（fail-closed）。
- v0 不信任环境变量：子进程环境由白名单重建（PATH、HOME、TERM、LANG、TMPDIR 等），
  丢弃 LD_PRELOAD / LD_LIBRARY_PATH / LD_DEBUG 这类。

## 2. 文件布局（v0，实际路径可配置）

```
/data/local/tmp/oroot/            可执行文件与运行时，全部由 root 创建
  orootd                          daemon
  su                              客户端（符号链接到 orootd 也行，按 argv[0] 分派）
  run/daemon.sock                 SOCK_SEQPACKET，0666（身份靠 peercred 把关）
  run/manager.sock                SOCK_SEQPACKET，0660
  policy.json                     v0 静态策略
  log/
```

正式版才考虑 `/data/oroot`、init 拉起、SELinux 标签。socket 设 0666 是因为不同 app 的 uid 不同；
安全性不依赖文件权限，只依赖 peercred + 判定。

## 3. wire 协议

传输：AF_UNIX `SOCK_SEQPACKET`，一条消息一个包，UTF-8 JSON 对象，`type` 为判别字段，
单包上限 64 KiB。双方都忽略不认识的字段；版本不匹配直接关连接。

### 3.1 su ↔ daemon

| type | 方向 | 字段 | 说明 |
|---|---|---|---|
| `c.hello` | C→D | `v:int`、`argv:[string]`、`cwd:string`、`env:{string:string}`、`want_uid:0` | 必须紧跟 3 个 fd（stdin/stdout/stderr，顺序固定） |
| `c.signal` | C→D | `signo:int` | 转发给子进程组 |
| `s.started` | D→C | `pid:int`、`pgid:int` | 子进程已 exec |
| `s.exit` | D→C | `code:int`、`signal:int` | 二者取一，非零的那个有效 |
| `s.denied` | D→C | `reason:string` | `policy` / `no_manager` / `timeout` / `busy` / `bad_identity` |
| `s.error` | D→C | `code:string`、`message:string` | 协议或内部错误 |

时序：

1. 客户端连接后立即发 `c.hello`（带 3 个 fd）。
2. daemon 取 peercred，构造请求，交给判定者。等待上限 60 秒，超时拒绝。
3. 拒绝 → `s.denied`，关连接，不派生任何进程。
4. 允许 → 派生并设置凭据，把收到的 3 个 fd 装到子进程 0/1/2；发 `s.started`。
5. 子进程退出，daemon 回收，发 `s.exit`。

连接断开：

- 判定还没回来：取消请求。
- 已经 started：**不杀子进程**，daemon 继续回收，只是不再能转发信号。
  这样 `su -c 'some_daemon &'` 的子孙不会因为 su 自己退出而死。是否改成发 SIGHUP 留作可配置项。

### 3.2 manager ↔ daemon

| type | 方向 | 字段 | 说明 |
|---|---|---|---|
| `m.hello` | M→D | `v:int`、`cert_sha256:string`、`pkg:string` | 身份校验通过才登记为当前 manager |
| `d.request` | D→M | `id:string`、`caller:{uid,pid,start_time,cmdline,exe,complete}`、`request:{argv,cwd,env}` | 请求判定 |
| `m.decision` | M→D | `id:string`、`allow:bool`、`scope:"once"\|"process"\|"forever"` | 必须回 `id` 对应的请求 |
| `d.cancel` | D→M | `id:string` | 客户端已断开，撤销 |

- 同一时刻只保留一个 manager 连接，新连接通过校验会替换旧的。
- daemon **不持久化**任何判定；"记住"由 App 侧存储。daemon 只负责按每次请求去问。
  这样权限规则只有一份，在 App 手里，符合分工。
- `once` 只对这一次 exec 生效；`process` 指同一 `(pid,start_time)` 的后续请求自动允许；
  `forever` 由 App 自己记住，daemon 不关心。
- pending 队列上限 4，超出回 `busy`。

## 4. su 命令行契约

```
su [-c COMMAND] [--] [USER]
```

- USER 省略或为 `0`/`root`；其他值 v0 直接报错退出（不做多用户）。
- `-c` 不写时执行交互 shell（`/system/bin/sh`）。
- stdout/stderr 原样继承，退出码：0 成功；子进程正常退出用其 code；被信号杀用 128+N；
  `126` 被拒；`127` exec 失败；`2` 用法或协议错误。
- 信号：SIGINT/SIGTERM/SIGHUP 收到后转成 `c.signal` 发给 daemon，自己继续等退出码。
- 客户端不依赖 setuid 位，也不需要 root 身份；它只负责转发。

## 5. 模块划分与编译单元

每个都单独可编译、可测，不互相 import 内部实现：

| 包 | 职责 | 依赖 | 测试 |
|---|---|---|---|
| `pkg/wire` | 消息结构、编解码、fd 收发的帧约定 | 仅标准库 | socketpair 单测 |
| `pkg/peercred` | SO_PEERCRED + /proc 身份补全 | golang.org/x/sys/unix | 本机单测 |
| `pkg/policy` | `Decider` 接口 + v0 文件策略 | wire | 纯单测 |
| `pkg/daemon` | 接入、判定调度、派生、回收、信号 | wire/peercred/policy | 已 root 设备集成 |
| `pkg/client` | su 客户端逻辑 | wire | 已 root 设备集成 |
| `cmd/orootd`、`cmd/su` | 入口，只做参数和装配 | 上面各包 | — |

判定者接口（App 侧按这个实现或适配）：

```go
type Decision struct {
    Allow bool
    Scope string // "once" | "process" | "forever"
}
type Decider interface {
    Decide(ctx context.Context, req Request) (Decision, error)
}
```

`pkg/policy` 先提供一个读 `policy.json` 的实现，纯测试用：

```json
{
  "manager": {"uid": 1000, "cert_sha256": "..."},
  "default": "deny",
  "rules": [{"uid": 2000, "argv_prefix": ["id"], "action": "allow"}]
}
```

规则匹配条件：caller.uid 相等且 argv 以 `argv_prefix` 开头。没有通配符、没有正则，避免自己造
策略语言的坑。正式版这个文件不进判定路径，只在 manager 不在时作为最后的保底（或者干脆不要）。

## 6. 子进程派生细节

- 凭据：`setgroups(0, NULL)` → `setresgid(0,0,0)` → `setresuid(0,0,0)`；
  由 Go `SysProcAttr.Credential` 在 fork 后 exec 前完成（这点 Go 运行时保证顺序正确）。
- fd：`os.StartProcess` 用 `ProcAttr.Files` 把三个客户端 fd 放到 0/1/2；其余 fd 应全部 CLOEXEC，
  派生完 daemon 自己关掉本地副本。
- 环境：白名单重建，`PATH=/system/bin:/system/xbin:/vendor/bin`，`HOME=/data/local/tmp/oroot/home`，
  保留客户端传的 `TERM`、`LANG`、`TMPDIR`。
- 进程组：子进程 `Setpgid` 成独立组，方便 `c.signal` 用 `kill(-pgid, sig)`。
  v0 不建 pty、不抢控制终端，交互 shell 的 job control 可能不完美，先接受。
- SELinux：v0 子进程继承 daemon 的上下文，不做 `setcon`。它直接决定 daemon 启动时所在域，
  是后面注入层要解决的问题；用户态先不碰。
- 守护方式：daemon 自己是普通后台进程，父进程退出不影响它（`setsid`）。不注册为 Android service。

## 7. 验证计划（在已 root 的真机上，全部手动）

A. 起点：用现有的 root 方式（Magisk 等）开一个 root shell，启动 orootd；确认 socket 出现。
B. 允许链路：adb shell（uid 2000）跑 `su -c id`，策略放行，应看到 `uid=0`，退出码 0。
C. 拒绝链路：策略拒绝时退出 126，`ps` 里没有多余 shell。
D. 攻击面：JSON 里伪造 uid 无效；子进程 `/proc/<pid>/fd` 只剩 0/1/2（加必要的）；
   `LD_PRELOAD` 被丢；pid 复用被 starttime 挡；200 次连续调用后 daemon 的 fd 数、
   子进程数回落、无僵尸。
E. 断连：客户端断开后子进程继续跑并被正确回收；判定中客户端断开，请求取消。
F. 记录 `dmesg` 里的 avc denied，出现就停手报告，不改策略硬绕。

中止条件（硬规矩）：真机上出现 kernel panic、bootloop、boot_id 变化，立刻停止，不重试，
不自行改方案继续，先报告现象和当时的操作。

## 8. 待你确认

1. 语言用 Go（静态交叉编译 arm64，二进制 3–5 MB）？还是你要 C。
2. manager 只认 uid + 证书指纹，够不够；App 侧现在有没有固定的包名/签名方便写进配置。
3. v0 路径放 `/data/local/tmp/oroot`，可以吗。
4. 测试真机的型号、Android 版本、当前 root 方式（我要按它写验证命令）。
