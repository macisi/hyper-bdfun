package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import com.aritxonly.bdfun.core.model.video.SponsorSegment
import kotlin.math.roundToInt

internal val LocalSponsorSegments = compositionLocalOf<List<SponsorSegment>> { emptyList() }

/** 仅裁剪轨道，播放、缓冲和未播放部分沿用原配色，拖动手柄不受影响。 */
@Composable
internal fun Modifier.sponsorDots(segments: List<SponsorSegment>, duration: () -> Long): Modifier {
    if (segments.isEmpty()) return this
    return then(remember(segments, duration) { sponsorTrackMask(segments, duration) })
}

internal class SponsorDotLayout(span: Float, height: Float) {
    val count = (span / (height * 1.9f)).roundToInt().coerceAtLeast(1)
    private val diameter = minOf(height, span * 0.8f / count)
    private val gap = (span - diameter * count) / (count + 1)
    val radius = diameter / 2f
    fun center(index: Int) = gap + radius + index * (diameter + gap)
}

private fun sponsorTrackMask(segments: List<SponsorSegment>, duration: () -> Long): Modifier =
    Modifier.drawWithCache {
        val total = duration()
        if (total <= 0 || size.isEmpty()) return@drawWithCache onDrawWithContent { drawContent() }

        // 缓存整条轨道的轮廓。进度更新只复用裁剪路径，不重新计算各点位置。
        val track = Path()
        var cursor = 0f
        val ordered = segments.sortedBy { it.startMs }
        var next = 0
        while (next < ordered.size) {
            val segment = ordered[next++]
            var endMs = segment.endMs
            // 相邻或重叠的区间共用同一排点，交界处不留双倍空隙。
            while (next < ordered.size && ordered[next].startMs <= endMs) {
                endMs = maxOf(endMs, ordered[next++].endMs)
            }
            val start = (segment.startMs.toFloat() / total * size.width).coerceIn(cursor, size.width)
            val end = (endMs.toFloat() / total * size.width).coerceIn(0f, size.width)
            if (end <= start) continue
            if (start > cursor) track.addRect(Rect(cursor, 0f, start, size.height))
            val dots = SponsorDotLayout(end - start, size.height)
            repeat(dots.count) { index ->
                track.addOval(Rect(Offset(start + dots.center(index), size.height / 2f), dots.radius))
            }
            cursor = end
        }
        if (cursor < size.width) track.addRect(Rect(cursor, 0f, size.width, size.height))
        onDrawWithContent {
            clipPath(track) { this@onDrawWithContent.drawContent() }
        }
    }
