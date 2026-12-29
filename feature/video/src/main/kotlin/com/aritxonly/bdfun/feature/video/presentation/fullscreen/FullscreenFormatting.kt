package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.findActiveSubtitleCue
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.aritxonly.bdfun.design.HyperCornerShape

fun hasNextPage(info: FullscreenPlayerInfo): Boolean {
    if (info.localNext != null) return true
    if (info.pages.size <= 1) return false
    val index = info.pages.indexOfFirst { it.cid == info.currentCid }
    return index >= 0 && index + 1 < info.pages.size
}

fun viewerText(info: FullscreenPlayerInfo): String {
    val text = info.onlineText.ifBlank {
        if (info.onlineCount > 0) compactCount(info.onlineCount) else ""
    }
    return if (text.isBlank()) "" else "${text}人正在看"
}

fun compactCount(value: Long): String {
    if (value < 10_000) return value.toString()
    if (value >= 100_000_000) return trimCount(value / 100_000_000.0) + "亿"
    return trimCount(value / 10_000.0) + "万"
}

internal fun trimCount(value: Double): String {
    val one = "%.1f".format(Locale.CHINA, value)
    return if (one.endsWith(".0")) one.dropLast(2) else one
}

fun trimSpeed(value: Float): String {
    val one = "%.2f".format(Locale.CHINA, value)
    return one.trimEnd('0').trimEnd('.')
}

// 全屏时钟每秒刷新一次：复用线程级 formatter，别每秒新建。
private val clockFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("HH:mm", Locale.CHINA)
}

fun clockText(): String = clockFormatter.get()!!.format(Date())

/** 字幕层：控件自动隐藏后仍然显示当前句；竖屏紧凑模式对齐官方 App 胶囊样式与右上角 AI 标识。 */
@Composable
fun SubtitleOverlay(
    cues: List<SubtitleCue>,
    positionMs: Long,
    bottomPadding: androidx.compose.ui.unit.Dp,
    compact: Boolean = false,
    isAi: Boolean = false,
) {
    if (cues.isEmpty()) return
    val cue = remember(cues, positionMs) { findActiveSubtitleCue(cues, positionMs) } ?: return
    val horizontalOuter = if (compact) 16.dp else 40.dp
    val corner = if (compact) 6.dp else 8.dp
    val innerH = if (compact) 10.dp else 14.dp
    val innerV = if (compact) 4.dp else 6.dp
    val textSize = if (compact) 13.sp else 17.sp
    val lineHeight = if (compact) 18.sp else 24.sp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalOuter)
            .padding(bottom = bottomPadding),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .clip(HyperCornerShape(corner))
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = innerH, vertical = innerV),
        ) {
            Text(
                text = cue.text,
                color = Color.White,
                fontSize = textSize,
                lineHeight = lineHeight,
                fontWeight = if (compact) FontWeight.Medium else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = if (isAi) Modifier.padding(end = if (compact) 10.dp else 14.dp) else Modifier,
            )
            if (isAi) {
                Text(
                    text = "AI",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = if (compact) 7.sp else 9.sp,
                    lineHeight = if (compact) 8.sp else 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

fun formatPlayTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
