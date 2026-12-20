package com.mimi.manager.data

import android.os.Build

/**
 * 首页环境检测：KernelSU、Magisk、SELinux、架构、主模块状态等。
 *
 * 不需要 root 的项（架构、系统版本）直接读取系统 API；
 * 其余项通过一次 su -c 命令收集。没有 root 或未授权时显示「需要 root」，
 * 不使用占位假数据，也不会崩溃。
 */
object EnvironmentChecker {

    /** 检测结果，字段都是界面上直接展示的文本。 */
    data class EnvironmentInfo(
        val root: String,
        val kernelSu: String,
        val magisk: String,
        val selinux: String,
        val architecture: String,
        val android: String,
        val mimiModule: String
    )

    /** 执行检测并返回结果。 */
    suspend fun detect(): EnvironmentInfo {
        // 架构来自设备自身支持列表，无需 root
        val architecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "未知"
        val android = "Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）"

        // 一次 su 调用收集多项状态，减少授权弹窗和进程开销。
        // 在 Kotlin 原始字符串里，shell 的 $ 必须写成 ${'$'} 才不会当成模板变量。
        val command = """
            if [ -d /data/adb/ksu ]; then echo ksu=1; else echo ksu=0; fi
            if [ -d /data/adb/magisk ]; then echo magisk=1; else echo magisk=0; fi
            if [ -d /data/adb/modules/mimi ]; then echo mimi=1; else echo mimi=0; fi
            v=${'$'}(getenforce 2>/dev/null)
            [ -z "${'$'}v" ] && v=${'$'}(cat /sys/fs/selinux/enforce 2>/dev/null)
            echo "selinux=${'$'}v"
        """.trimIndent()

        val result = RootShell.exec(command)
        val hasRoot = result.exitCode == 0

        // 解析 key=value 输出行
        val values = HashMap<String, String>()
        result.output.lineSequence().forEach { line ->
            val index = line.indexOf('=')
            if (index > 0) {
                values[line.substring(0, index).trim()] = line.substring(index + 1).trim()
            }
        }

        // SELinux：getenforce 返回 Enforcing/Permissive，enforce 文件返回 1/0
        val selinux = when (values["selinux"]) {
            "Enforcing", "1" -> "Enforcing"
            "Permissive", "0" -> "Permissive"
            else -> if (hasRoot) "未知" else "需要 root"
        }

        return EnvironmentInfo(
            root = if (hasRoot) "可用" else "不可用（未授权）",
            kernelSu = flagText(hasRoot, values["ksu"] == "1", "已安装", "未检测到"),
            magisk = flagText(hasRoot, values["magisk"] == "1", "已安装", "未检测到"),
            selinux = selinux,
            architecture = architecture,
            android = android,
            mimiModule = flagText(hasRoot, values["mimi"] == "1", "已加载", "未找到")
        )
    }

    /**
     * 把布尔状态转成展示文本：
     * 没有 root 时统一显示「需要 root」，不把误判当成结论。
     */
    private fun flagText(
        hasRoot: Boolean,
        detected: Boolean,
        found: String,
        notFound: String
    ): String = when {
        !hasRoot -> "需要 root"
        detected -> found
        else -> notFound
    }
}
