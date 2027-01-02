package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.theme.tabularNumbers

@Composable
internal fun BoxScope.GridCoverMetrics(
    video: VideoItem,
    reserveMeta: Boolean,
    scale: Float = 1f,
    showCounts: Boolean = true,
) {
    val gridStyle = LocalGridCardStyle.current
    val metricScale = scale * gridStyle.metricsScale
    if (!showCounts) {
        CompactDurationPill(video, metricScale)
        return
    }
    val hasPlay = video.play > 0
    val hasDanmaku = gridStyle.showDanmaku && video.danmaku > 0
    val hasDuration = video.duration > 0
    if (!hasPlay && !hasDanmaku && !hasDuration && !reserveMeta) return

    val textStyle = TextStyle(
        fontSize = 10.5.sp * metricScale,
        lineHeight = 12.5.sp * metricScale,
        fontWeight = FontWeight.Medium,
        shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 3f),
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    ).tabularNumbers()

    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(38.dp)
            .background(rememberCoverBottomScrim()),
    )
    Row(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasPlay) CoverMetricCount(play = true, count = video.play, metricScale = metricScale, style = textStyle)
            if (hasDanmaku) CoverMetricCount(play = false, count = video.danmaku, metricScale = metricScale, style = textStyle)
        }
        if (hasDuration) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = formatDuration(video.duration),
                color = Color.White,
                style = textStyle,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun CoverMetricCount(
    play: Boolean,
    count: Long,
    metricScale: Float,
    style: TextStyle,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MetricGlyph(play = play, color = Color.White, size = 12.dp * metricScale)
        Spacer(Modifier.width(2.5.dp))
        Text(
            text = formatCount(count),
            color = Color.White,
            style = style,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun BoxScope.CompactDurationPill(video: VideoItem, metricScale: Float) {
    if (video.duration <= 0) return
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 6.dp, bottom = 6.dp)
            .clip(HyperCornerShape(5.dp))
            .background(Color(0xB809090B))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Text(
            text = formatDuration(video.duration),
            color = Color.White,
            style = TextStyle(
                fontSize = 10.5.sp * metricScale,
                lineHeight = 12.sp * metricScale,
                fontWeight = FontWeight.Medium,
            ).tabularNumbers(),
        )
    }
}
