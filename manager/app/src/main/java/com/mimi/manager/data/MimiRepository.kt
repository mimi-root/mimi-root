package com.mimi.manager.data

/**
 * Mimi 模块的文件读写仓库。
 *
 * 所有路径都指向 KernelSU 模块目录；读写通过 [RootShell] 的 root 权限完成。
 * 当前模块版本不保证存在 mimi.log，日志页在读取失败时显示“暂无日志”。
 */
object MimiRepository {

    const val MODULE_DIR = "/data/adb/modules/mimi"
    const val MODE_FILE = "$MODULE_DIR/mode"
    const val ALLOWLIST_FILE = "$MODULE_DIR/allowlist.conf"
    const val LOG_FILE = "$MODULE_DIR/mimi.log"

    /** 允许的模式值 */
    const val MODE_DENY = "deny"
    const val MODE_ALLOWLIST = "allowlist"

    /** 合法包名：至少含一个点，仅允许字母数字下划线和点 */
    private val PACKAGE_PATTERN =
        Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    /** 单引号安全转义，防止包名或路径被 shell 解释 */
    private fun shellQuote(value: String): String {
        return "'" + value.replace("'", "'\\''") + "'"
    }

    /** 校验包名，避免把任意内容拼进 shell 命令 */
    fun isValidPackageName(name: String): Boolean {
        return name.length <= 255 && PACKAGE_PATTERN.matches(name)
    }

    /** 读取当前模式；失败或文件缺失时返回 null */
    suspend fun readMode(): String? {
        val result = RootShell.exec("cat ${shellQuote(MODE_FILE)} 2>/dev/null")
        if (result.exitCode != 0) return null
        val mode = result.output.trim()
        return if (mode == MODE_ALLOWLIST) MODE_ALLOWLIST else MODE_DENY
    }

    /** 写入模式；只接受 deny / allowlist 两个值 */
    suspend fun setMode(mode: String): Boolean {
        if (mode != MODE_DENY && mode != MODE_ALLOWLIST) return false
        val result = RootShell.exec(
            "printf '%s\\n' ${shellQuote(mode)} > ${shellQuote(MODE_FILE)}"
        )
        return result.exitCode == 0
    }

    /** 读取白名单；文件缺失或读取失败返回空列表，重复包名只保留一条 */
    suspend fun readAllowlist(): List<String> {
        val result = RootShell.exec("cat ${shellQuote(ALLOWLIST_FILE)} 2>/dev/null")
        if (result.exitCode != 0) return emptyList()
        return result.output
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .distinct()
            .toList()
    }

    /** 添加包名；重复添加不会产生多行 */
    suspend fun addPackage(pkg: String): Boolean {
        if (!isValidPackageName(pkg)) return false
        val quoted = shellQuote(pkg)
        val file = shellQuote(ALLOWLIST_FILE)
        // 先确保文件存在，再在未命中时追加
        val result = RootShell.exec(
            "touch $file; grep -qxF $quoted $file || echo $quoted >> $file"
        )
        return result.exitCode == 0
    }

    /** 删除包名；同时保留文件中的其他行与注释 */
    suspend fun removePackage(pkg: String): Boolean {
        if (!isValidPackageName(pkg)) return false
        val quoted = shellQuote(pkg)
        val file = shellQuote(ALLOWLIST_FILE)
        val temp = shellQuote("$ALLOWLIST_FILE.tmp")
        // grep 未命中返回 1，这里用 || true 避免中断后续 mv
        val result = RootShell.exec(
            "grep -vxF $quoted $file > $temp || true; mv -f $temp $file"
        )
        return result.exitCode == 0
    }

    /**
     * 读取模块日志；文件不存在或读取失败返回 null。
     * 输出过长时只保留尾部，避免一次性占用过多内存。
     */
    suspend fun readLog(): String? {
        val result = RootShell.exec("cat ${shellQuote(LOG_FILE)} 2>/dev/null")
        if (result.exitCode != 0) return null
        val text = result.output
        val maxChars = 200_000
        return if (text.length > maxChars) {
            "…（内容过长，仅显示最后部分）\n" + text.takeLast(maxChars)
        } else {
            text
        }
    }
}
