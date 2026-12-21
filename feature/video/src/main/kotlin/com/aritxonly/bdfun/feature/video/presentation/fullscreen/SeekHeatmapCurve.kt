package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

data class SeekHeatmapDisplay(
    val buckets: List<Float> = emptyList(),
    val onlyWhileScrubbing: Boolean = false,
)

/**
 * 在进度条基线上方绘制 YouTube Most Replayed 风格的三次贝塞尔填充波峰曲线。
 */
@Composable
internal fun SeekHeatmapCurve(
    buckets: List<Float>,
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (buckets.size < 2) return
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val strokePath = Path()
        val fillPath = Path()
        val count = buckets.size
        var prevX = 0f
        var prevY = h * (1f - buckets[0].coerceIn(0f, 1f) * 0.92f)
        strokePath.moveTo(prevX, prevY)
        fillPath.moveTo(0f, h)
        fillPath.lineTo(prevX, prevY)

        for (i in 1 until count) {
            val x = w * i.toFloat() / (count - 1).toFloat()
            val y = h * (1f - buckets[i].coerceIn(0f, 1f) * 0.92f)
            val cx = (prevX + x) * 0.5f
            strokePath.cubicTo(cx, prevY, cx, y, x, y)
            fillPath.cubicTo(cx, prevY, cx, y, x, y)
            prevX = x
            prevY = y
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        val unplayedBrush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.24f),
            1f to Color.White.copy(alpha = 0.04f),
            startY = 0f,
            endY = h,
        )
        drawPath(path = fillPath, brush = unplayedBrush)
        drawPath(path = strokePath, color = Color.White.copy(alpha = 0.36f), style = Stroke(width = 1.dp.toPx()))

        val playedEnd = w * progress.coerceIn(0f, 1f)
        if (playedEnd > 0.5f) {
            clipRect(left = 0f, top = 0f, right = playedEnd, bottom = h) {
                val playedBrush = Brush.verticalGradient(
                    0f to accentColor.copy(alpha = 0.50f),
                    1f to accentColor.copy(alpha = 0.08f),
                    startY = 0f,
                    endY = h,
                )
                drawPath(path = fillPath, brush = playedBrush)
                drawPath(path = strokePath, color = accentColor.copy(alpha = 0.88f), style = Stroke(width = 1.2.dp.toPx()))
            }
        }
    }
}
