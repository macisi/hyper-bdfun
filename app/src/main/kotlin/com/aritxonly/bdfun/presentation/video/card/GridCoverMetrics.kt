package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.GridCoverMetrics(video: VideoItem, reserveMeta: Boolean, scale: Float = 1f) {
    if (video.duration <= 0) return
    val gridStyle = LocalGridCardStyle.current
    val metricScale = scale * gridStyle.metricsScale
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
                fontFeatureSettings = "tnum",
            ),
        )
    }
}
