package com.mimi.manager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.mimi.manager.data.MimiRepository
import kotlinx.coroutines.launch

/**
 * 首页：显示当前模式，并提供 deny/allowlist 切换开关。
 *
 * 无 root 环境读不到 mode 文件时，界面显示 deny（安全默认值），
 * 操作失败会通过下方的提示信息告知用户。
 */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var allowlistEnabled by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    // 首次进入时读取真实模式
    LaunchedEffect(Unit) {
        val mode = MimiRepository.readMode()
        allowlistEnabled = (mode == MimiRepository.MODE_ALLOWLIST)
        loading = false
        if (mode == null) {
            hint = "无法读取模式（需要 root），当前按 deny 显示"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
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

        Spacer(modifier = Modifier.height(8.dp))

        // 标语
        Text(
            text = AppInfo.SLOGAN,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
