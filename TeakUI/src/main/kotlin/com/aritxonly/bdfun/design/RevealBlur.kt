package com.aritxonly.bdfun.design

import androidx.compose.ui.Modifier
import kotlin.math.roundToInt
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.translate

private fun blurActive(progress: Float) =
    android.os.Build.VERSION.SDK_INT >= 31 && progress > 0f && progress < 1f

/** 动画时在模糊前截取可见正文，外层不再裁切模糊的扩散边缘。 */
fun Modifier.clipRevealHeight(progress: Float): Modifier = drawWithContent {
    if (blurActive(progress)) drawContent()
    else clipRect { this@drawWithContent.drawContent() }
}

fun Modifier.revealBlur(topPx: Float, progress: Float): Modifier =
    if (blurActive(progress)) animatedRevealBlur(topPx, progress) else this

private fun Modifier.animatedRevealBlur(topPx: Float, progress: Float): Modifier = composed {
    val layer = rememberGraphicsLayer()
    drawWithContent {
        val start = topPx.coerceIn(0f, size.height)
        val bottom = start + (size.height - start) * progress
        // 超长正文仅模糊正在露出的末段，避免为整篇内容分配离屏缓冲区。
        val top = maxOf(start, bottom - 240.dp.toPx())
        clipRect(bottom = top) { this@drawWithContent.drawContent() }
        val visible = (bottom - top).roundToInt()
        if (visible == 0) return@drawWithContent

        val radius = 6.dp.toPx() * (1f - progress)
        layer.renderEffect = BlurEffect(radius, radius, TileMode.Decal)
        // 只录制新露出的部分。四周留出透明像素，让模糊自然扩散而不露出下一行。
        val pad = kotlin.math.ceil(radius * 3f).toInt()
        val extra = pad.toFloat()
        layer.record(size = IntSize(size.width.roundToInt() + 2 * pad, visible + 2 * pad)) {
            translate(left = extra, top = extra - top) {
                clipRect(top = top, bottom = top + visible, right = this@drawWithContent.size.width) {
                    this@drawWithContent.drawContent()
                }
            }
        }
        translate(left = -extra, top = top - extra) { drawLayer(layer) }
    }
}
