package com.mimi.manager.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.mimi.manager.AppInfo

/**
 * 关于页：显示版本号、标语和 GitHub 链接。
 * 链接使用 ClickableText 实现，点击后用系统浏览器打开。
 */
@Suppress("DEPRECATION")
@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Mimi Manager", style = MaterialTheme.typography.headlineSmall)
        Text("版本：${AppInfo.VERSION}", style = MaterialTheme.typography.bodyLarge)
        Text(
            text = AppInfo.SLOGAN,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )

        // 可点击的超链接文本
        val linkText = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = Color(0xFF1A73E8),
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline
                )
            ) {
                append("GitHub：")
                pushStringAnnotation(tag = "url", annotation = AppInfo.GITHUB_URL)
                append(AppInfo.GITHUB_URL)
                pop()
            }
        }

        ClickableText(
            text = linkText,
            style = MaterialTheme.typography.bodyMedium,
            onClick = { offset ->
                // 命中链接区域才打开浏览器
                linkText.getStringAnnotations(tag = "url", start = offset, end = offset)
                    .firstOrNull()
                    ?.let { annotation ->
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(annotation.item))
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            // 没有可用浏览器时静默忽略
                        }
                    }
            }
        )
    }
}
