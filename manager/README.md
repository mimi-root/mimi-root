# Mimi Manager

Mimi root 权限管控的 Android 原生管理端（Kotlin + Jetpack Compose + Material 3）。

- 仓库：<https://github.com/mimi-root/mimi-root>
- 包名 / applicationId：`com.mimi.manager`
- 应用名：Mimi Manager
- 最低系统：Android 12（API 31），targetSdk 35
- 仅支持 arm64-v8a
- 版本：v0.2-beta（versionCode 2）

## 功能

| 页面 | 功能 |
|---|---|
| 首页 | 显示当前模式（deny / allowlist），Switch 切换并写回 `mode`，底部是标语“没有 Mimi 的许可，寸步难行” |
| 白名单 | LazyColumn 显示已授权包名；顶部输入框 + 按钮添加；长按列表项弹出 AlertDialog 确认删除 |
| 日志 | 读取 `/data/adb/modules/mimi/mimi.log`，不存在或为空显示“暂无日志”，可手动刷新 |
| 关于 | 显示版本号 v0.2-beta、标语，ClickableText 的 GitHub 链接点击跳转浏览器 |

所有读写都通过 `su -c <命令>` 完成（`RootShell` 封装），包名会先校验格式、
再做 shell 单引号转义，不会把用户输入原样拼进命令。
没有 root 时读取返回空值、写操作返回失败，界面显示提示但不会崩溃。

## 项目结构

```
manager/
  build.gradle.kts / settings.gradle.kts / gradle.properties
  gradlew / gradlew.bat
  gradle/wrapper/gradle-wrapper.properties
  gradle/wrapper/gradle-wrapper.jar
  README.md
  app/
    build.gradle.kts / proguard-rules.pro
    src/main/AndroidManifest.xml
    src/main/res/values/strings.xml
    src/main/res/values/themes.xml
    src/main/res/values-night/themes.xml
    src/main/java/com/mimi/manager/
      MainActivity.kt          入口 + Scaffold + NavigationBar + NavHost
      AppState.kt              AppInfo 常量、MimiTab 枚举
      data/RootShell.kt        su -c 执行封装
      data/MimiRepository.kt   mode / allowlist.conf / mimi.log 读写
      ui/theme/Theme.kt        Material 3 动态取色
      ui/screens/HomeScreen.kt
      ui/screens/AllowlistScreen.kt
      ui/screens/LogScreen.kt
      ui/screens/AboutScreen.kt
```

## 构建

需要 Android SDK（compileSdk 35）和 JDK 17。

- Android Studio：直接打开 `manager/` 目录，等待 Gradle 同步后 Build APK。
- 命令行：

```sh
cd manager
./gradlew :app:assembleDebug
```

> 在 arm64 主机（如 Termux/proot）上构建时，Android Gradle 插件自带的
> linux-x86_64 aapt2 无法直接执行，可用
> `-Pandroid.aapt2FromMavenOverride=<aapt2 wrapper>` 指向一个用 qemu 执行
> x86_64 aapt2 的脚本；x86_64 电脑/Android Studio 上不需要这一步。

`gradlew`、`gradlew.bat`、`gradle/wrapper/gradle-wrapper.jar` 已随工程提供
（Gradle 8.9）。如果它们缺失，可在装有 Gradle 8.9 的机器上执行
`gradle wrapper --gradle-version 8.9` 重新生成。

## 依赖版本

- AGP 8.7.3
- Kotlin 2.0.21 + `org.jetbrains.kotlin.plugin.compose` 2.0.21
  （Kotlin 2.0 起 Compose 编译器随 Kotlin 版本绑定，由该插件启用，
  不再单独配置 `kotlinCompilerExtensionVersion`）
- Compose BOM 2024.10.01、Material 3
- Navigation Compose 2.8.4
- Coroutines 1.9.0

## 已知限制

- 模块的 rootd 目前只往 stderr 打日志，尚未写 `mimi.log`，日志页通常
  显示“暂无日志”。
- 未在本环境实际编译（环境里没有 JDK / Android SDK）；首次同步若报
  依赖版本问题，按 Android Studio 提示升级即可。
