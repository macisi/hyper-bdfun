package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.theme.tabularNumbers
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 列表视频行的播放量、弹幕数及可选后缀（如发布时间）。 */
@Composable
internal fun SpaceVideoStats(video: VideoItem, hasMore: Boolean, suffix: String = "") {
    val tint = MiuixTheme.colorScheme.onBackgroundVariant
    val numStyle = LocalTextStyle.current.tabularNumbers()
    Row(Modifier.fillMaxWidth().padding(end = if (hasMore) 28.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        MetricGlyph(play = true, color = tint)
        Text(formatCount(video.play), color = tint, style = numStyle, fontSize = 11.sp, maxLines = 1, softWrap = false)
        Spacer(Modifier.width(4.dp))
        MetricGlyph(play = false, color = tint)
        Text(formatCount(video.danmaku), color = tint, style = numStyle, fontSize = 11.sp, maxLines = 1, softWrap = false)
        if (suffix.isNotBlank()) {
            Text("· $suffix", color = tint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
