package com.mimi.manager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mimi.manager.AppInfo
import com.mimi.manager.data.EnvironmentChecker
import com.mimi.manager.data.MimiRepository
import kotlinx.coroutines.launch

/**
 * 首页：
 * - 当前模式卡片 + deny/allowlist 切换开关
 * - 环境检测卡片（KernelSU / Magisk / SELinux / 架构 / 系统版本 / 主模块）
 * - 底部标语
 *
 * 无 root 环境读不到 mode 文件时，界面显示 deny（安全默认值），
 * 环境检测显示「需要 root」，不会崩溃。
 */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var allowlistEnabled by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var environment by remember { mutableStateOf<EnvironmentChecker.EnvironmentInfo?>(null) }
    var environmentLoading by remember { mutableStateOf(true) }

    // 首次进入时读取真实模式
    LaunchedEffect(Unit) {
        val mode = MimiRepository.readMode()
        allowlistEnabled = (mode == MimiRepository.MODE_ALLOWLIST)
        loading = false
        if (mode == null) {
            hint = "无法读取模式（需要 root），当前按 deny 显示"
        }
    }

    // 环境检测（一次 su 调用，返回后更新卡片）
    LaunchedEffect(Unit) {
        environment = EnvironmentChecker.detect()
        environmentLoading = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "当前模式",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (allowlistEnabled) "allowlist（白名单）" else "deny（全部拒绝）",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("启用白名单", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "关闭时拒绝所有请求",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                // 切换开关：写 mode 文件
                Switch(
                    checked = allowlistEnabled,
                    enabled = !loading,
                    onCheckedChange = { checked ->
                        allowlistEnabled = checked
                        scope.launch {
                            val target = if (checked) {
                                MimiRepository.MODE_ALLOWLIST
                            } else {
                                MimiRepository.MODE_DENY
                            }
                            val ok = MimiRepository.setMode(target)
                            if (!ok) {
                                // 写入失败回滚显示
                                allowlistEnabled = !checked
                                hint = "切换失败：需要 root 权限"
                            } else {
                                hint = "已切换到 $target"
                            }
                        }
                    }
                )
            }
        }

        if (hint.isNotEmpty()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        // 环境检测卡片
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "环境检测",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(
                        enabled = !environmentLoading,
                        onClick = {
                            environmentLoading = true
                            scope.launch {
                                environment = EnvironmentChecker.detect()
                                environmentLoading = false
                            }
                        }
                    ) {
                        Text("刷新")
                    }
                }

                val info = environment
                if (info == null || environmentLoading) {
                    Text(
                        text = "检测中…",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                } else {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    EnvironmentRow("Root", info.root)
                    EnvironmentRow("KernelSU", info.kernelSu)
                    EnvironmentRow("Magisk", info.magisk)
                    EnvironmentRow("SELinux", info.selinux)
                    EnvironmentRow("架构", info.architecture)
                    EnvironmentRow("系统", info.android)
                    EnvironmentRow("主模块 mimi", info.mimiModule)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 标语
        Text(
            text = AppInfo.SLOGAN,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** 环境检测里的一行：左侧名称，右侧值。 */
@Composable
private fun EnvironmentRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
