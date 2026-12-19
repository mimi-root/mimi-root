package com.mimi.manager.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.mimi.manager.data.MimiRepository
import kotlinx.coroutines.launch

/**
 * 白名单页：
 * - 顶部输入框 + “添加”按钮，直接输入包名添加
 * - 下方 LazyColumn 显示已授权包名
 * - 长按列表项弹出 AlertDialog 确认删除
 *
 * 无 root 环境下列表为空，操作失败只显示提示，不崩溃。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllowlistScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var packages by remember { mutableStateOf<List<String>>(emptyList()) }
    var newPackage by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    // 读取白名单并去重，避免 LazyColumn 的 key 冲突
    fun refresh() {
        scope.launch {
            packages = MimiRepository.readAllowlist().distinct()
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Text("已授权应用", style = MaterialTheme.typography.titleLarge)

        // 顶部输入框与添加按钮
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newPackage,
                onValueChange = {
                    newPackage = it
                    inputError = ""
                },
                modifier = Modifier.weight(1f),
                label = { Text("包名") },
                placeholder = { Text("bin.mt.plus") },
                singleLine = true
            )
            Button(
                onClick = {
                    val pkg = newPackage.trim()
                    if (!MimiRepository.isValidPackageName(pkg)) {
                        inputError = "包名格式不正确"
                        return@Button
                    }
                    scope.launch {
                        val ok = MimiRepository.addPackage(pkg)
                        if (ok) {
                            newPackage = ""
                            hint = "已添加 $pkg"
                            refresh()
                        } else {
                            hint = "添加失败：需要 root 权限"
                        }
                    }
                },
                modifier = Modifier.padding(start = 8.dp)
            ) {
                Text("添加")
            }
        }

        if (inputError.isNotEmpty()) {
            Text(
                text = inputError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (hint.isNotEmpty()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (!loading && packages.isEmpty()) {
            Text(
                text = "暂无授权应用",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 24.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(packages, key = { it }) { pkg ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {},
                                onLongClick = { pendingDelete = pkg }
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pkg,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "长按删除",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    // 长按后的删除确认框
    pendingDelete?.let { pkg ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除白名单") },
            text = { Text("确定从白名单移除 $pkg 吗？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val ok = MimiRepository.removePackage(pkg)
                        pendingDelete = null
                        if (ok) {
                            hint = "已移除 $pkg"
                            refresh()
                        } else {
                            hint = "删除失败：需要 root 权限"
                        }
                    }
                }) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            }
        )
    }
}
