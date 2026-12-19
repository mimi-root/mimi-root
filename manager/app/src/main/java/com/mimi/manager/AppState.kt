package com.mimi.manager

/**
 * 应用级常量：版本、标语和项目主页。
 * 页面通过这里取值，避免在多个文件中重复硬编码。
 */
object AppInfo {
    /** 管理端与模块共用的版本号 */
    const val VERSION = "v0.2-beta"

    /** 首页和关于页展示的标语 */
    const val SLOGAN = "没有 Mimi 的许可，寸步难行"

    /** 项目 GitHub 仓库地址 */
    const val GITHUB_URL = "https://github.com/mimi-root/mimi-root"
}

/**
 * 底部导航的四个页面。
 * route 供 Navigation Compose 使用，label 是界面上显示的中文名称。
 */
enum class MimiTab(val route: String, val label: String) {
    HOME("home", "首页"),
    ALLOWLIST("allowlist", "白名单"),
    LOG("log", "日志"),
    ABOUT("about", "关于")
}
