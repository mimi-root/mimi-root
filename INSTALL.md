# 安装教程

> 只在 Android 测试机上操作。开始前确认：设备已解锁 Bootloader，已安装
> KernelSU 或 Magisk，手头有该机型的原生 boot 镜像（救砖用）。

## 一、准备

1. 确认设备架构为 arm64：`uname -m` 输出 `aarch64`。
2. 确认 root 管理器可用（KernelSU 或 Magisk 管理器能正常打开）。
3. 把 Mimi 模块 zip 传到手机（例如 `/sdcard/Download/mimi-v0.2-beta.zip`）。

## 二、刷入模块

### KernelSU

1. 打开 KernelSU 管理器 → 模块。
2. 点“安装”，选择 Mimi 模块 zip。
3. 等待安装完成，**重启设备**。

### Magisk

1. 打开 Magisk 管理器 → 模块。
2. “从本地安装”，选择同一个 zip。
3. 重启设备。

> 本模块的 `rootd` 由 `service.sh` 在 late_start 阶段后台启动。当前版本的
> `rootd.rc` 放在模块根目录，KernelSU 不会读取它（KernelSU 只注入
> `initrc/` 目录下的 `.rc`）。

## 三、验证是否生效

重启后，在 root shell（KernelSU/Magisk 管理器里的终端，或 adb）执行：

```sh
ps -A | grep rootd
ls -lZ /dev/socket/rootd.sock
logcat -d | grep -i mimi
dmesg | grep avc | tail -30
```

- `ps` 里应能看到 `rootd`，socket 应存在且权限为 `srw-rw-rw-`。
- 默认是 deny 模式，所有 su 请求都会被拒绝（退出码 126），属正常。

若 `dmesg` 出现 `avc: denied`，说明 SELinux 拦了某些操作：

```sh
su -c 'sh /data/adb/modules/mimi/avc-rules.sh'
```

把输出里的候选规则发到 Issue，由项目方确认后再补充到 `sepolicy.rule`。
**不要用 `setenforce 0` 关闭 SELinux 来绕过。**

## 四、配置白名单

默认 `mode` 为 `deny`，即全部拒绝。两种方式放行：

### 方式 A：管理端 App（Mimi Manager）

在“白名单”页输入包名添加，在首页打开“启用白名单”开关。

### 方式 B：命令行

```sh
# 添加包名并切到 allowlist 模式
su -c 'sh /data/adb/modules/mimi/rootctl.sh allow bin.mt.plus'

# 查看状态
su -c 'sh /data/adb/modules/mimi/rootctl.sh status'

# 切回全拒绝
su -c 'sh /data/adb/modules/mimi/rootctl.sh deny'
```

也可以直接编辑 `/data/adb/modules/mimi/allowlist.conf`（每行一个包名），
并把 `mode` 文件内容写成 `allowlist`。配置每次请求实时读取，无需重启 rootd。

## 五、验证放行

被放行的 App 调用 su 二进制，例如：

```sh
su -c id            # 由已放行 App 自己的 root 调用入口触发
```

期望看到 `uid=0(root)`。未放行时输出 `su: denied (exit_code=126)`。

> 注意：当前版本把 `su` 放在模块目录，普通 App 无法直接执行它，
> 需要 App 侧对接受支持的调用通道（后续版本补）。

## 六、卸载

- 管理器里禁用或卸载模块，重启即可。
- 手动删除 `/data/adb/modules/mimi` 后重启。

## 七、救砖

如果刷入后无法开机或循环重启：

1. **安全模式**：开机时按住音量下键，禁用所有模块后开机，再卸载 Mimi。
2. **fastboot**：刷回该机型的原生 boot 镜像：
   ```sh
   fastboot flash boot boot.img
   fastboot reboot
   ```
3. **Recovery**：如果装了 TWRP 等第三方 recovery，用文件管理器删除
   `/data/adb/modules/mimi`，然后重启。
4. KernelSU 管理器在电脑上可用 `ksud` 清理模块目录。

无法进入任何模式时，按机型的高通/联发科救砖流程处理。
