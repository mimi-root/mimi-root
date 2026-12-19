package com.mimi.manager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mimi.manager.data.MimiRepository
import kotlinx.coroutines.launch

/**
 * 日志页：读取 /data/adb/modules/mimi/mimi.log。
 * 文件不存在或读取失败时显示“暂无日志”。
 */
@Composable
fun LogScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var logText by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    fun refresh() {
        scope.launch {
            logText = MimiRepository.readLog()
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Mimi 日志", style = MaterialTheme.typography.titleLarge)
            Button(onClick = { refresh() }) {
                Text("刷新")
            }
        }

        val content = if (loading) {
            "读取中…"
        } else {
            val text = logText
            if (text.isNullOrEmpty()) "暂无日志" else text
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = content,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
            )
        }
    }
}
