package com.mimi.manager.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

/**
 * 通过 `su -c` 执行 root 命令的最小封装。
 *
 * 界面层不直接拼接危险命令：具体命令由 [MimiRepository] 生成，
 * 并且包名等用户输入已经过校验和 shell 转义。
 * 无 root 或 su 不可用时捕获异常并返回失败结果，避免管理端崩溃。
 */
object RootShell {

    /** 命令执行结果：退出码与合并后的输出字符串。 */
    data class Result(
        val exitCode: Int,
        val output: String
    )

    /**
     * 在 IO 线程执行 `su -c <command>`。
     *
     * 使用 Runtime.exec 的数组参数形式，效果等同于 `su -c "$command"`，
     * 但不会让系统再次拆分命令字符串。stderr 由独立线程读取，避免管道阻塞。
     */
    suspend fun exec(command: String): Result = withContext(Dispatchers.IO) {
        try {
            // 等价于 Runtime.getRuntime().exec("su -c " + command)，
            // 数组传参更安全，命令由单个 sh 进程解释
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))

            // 异步读取错误流，防止输出较多时阻塞主读取流程
            val errorText = StringBuilder()
            val errorReader = thread(start = true, name = "mimi-su-stderr") {
                try {
                    process.errorStream.bufferedReader().use { reader ->
                        errorText.append(reader.readText())
                    }
                } catch (_: Exception) {
                    // 读取错误流失败不影响主流程
                }
            }

            val standardOutput = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()
            errorReader.join()

            val combined = buildString {
                append(standardOutput)
                if (errorText.isNotEmpty()) {
                    append(errorText)
                }
            }.trim()

            Result(exitCode, combined)
        } catch (e: Exception) {
            // 没有 su、用户拒绝授权或进程异常
            Result(-1, e.message ?: "exec failed")
        }
    }

    /** 只返回执行结果的字符串，适合只需要输出的调用方。 */
    suspend fun execToString(command: String): String = exec(command).output
}
