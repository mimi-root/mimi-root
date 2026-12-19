# Mimi (own-root)

Mimi 是一套自研的 Android 用户态 Root 权限管理方案：KernelSU/Magisk 模块形态的
`rootd` 守护进程 + `su` 客户端 + 可插拔判定插件（`allowlist.so` / `deny.so`），
以及 Kotlin + Jetpack Compose 编写的管理端（`manager/`）。

- 仓库：<https://github.com/mimi-root/mimi-root>
- 当前版本：v0.2-beta（versionCode 2）

> Beta 警告：本项目处于早期测试阶段，仅在作者自己的 Android 测试机上验证。
> 刷入模块有变砖、循环重启、数据丢失的风险，请勿用于主力机。详见
> [SECURITY.md](SECURITY.md) 与 [INSTALL.md](INSTALL.md)。

## 功能

- 默认全拒绝（`deny.so`），su 请求返回 126。
- 通过 `mode` 文件切换到 `allowlist` 后，`allowlist.so` 按 `SO_PEERCRED` 的 uid
  匹配 `/data/system/packages.list` 中的包名，再按 `allowlist.conf` 精确放行。
- 允许后以 root 身份执行 `/system/bin/sh -c <cmd>`，返回退出码。
- 管理端四个页面：首页（模式开关）、白名单（增删）、日志、关于。

## 模块组成

| 目录 | 作用 |
|---|---|
| `mimi/` | 主模块：rootd、su、allowlist.so、deny.so |
| `mimi-safe-mode/` | 救砖模块：开机给主模块写 `disable` 并停止 rootd |
| `mimi-uninstaller/` | 卸载模块：清理主模块目录与残留文件 |
| `manager/` | Android 管理端（Kotlin + Compose） |

`mimi-safe-mode` 和 `mimi-uninstaller` 是独立的 KernelSU/Magisk 模块，用
`sh package-extras.sh` 打包为 `dist/mimi-safe-mode.zip`、`dist/mimi-uninstaller.zip`。

## 安装

模块 zip 在 Releases / 构建产物里，刷入方式、白名单配置、救砖与卸载步骤见
[INSTALL.md](INSTALL.md)。

安全警告与责任声明见 [SECURITY.md](SECURITY.md)。

## 交流与反馈

- Issue：<https://github.com/mimi-root/mimi-root/issues>
- 反馈时请附：机型、Android 版本、内核版本、root 管理器及版本、
  `logcat -d | grep -i mimi`、`dmesg | grep avc` 的输出（注意去掉敏感信息）。

## 许可证

本项目以 GPL-3.0-only 发布，见 [LICENSE](LICENSE)。
