package com.aritxonly.teakui.icons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import java.util.WeakHashMap

private data class OpticalScale(val source: ImageVector, val factor: Float)
private val originals = WeakHashMap<ImageVector, OpticalScale>()

/** 只改变视口内的绘制大小，保留固有尺寸、RTL 镜像和裁剪。 */
fun ImageVector.scale(scale: Float): ImageVector {
    require(scale.isFinite() && scale >= 0f) { "Icon scale must be finite and non-negative" }
    if (scale == 1f) return this
    val previous = synchronized(originals) { originals[this] }
    val source = previous?.source ?: this
    val factor = (previous?.factor ?: 1f) * scale
    require(factor.isFinite())
    if (factor == 1f) return source
    return with(source) {
        ImageVector.Builder(name, defaultWidth, defaultHeight, viewportWidth, viewportHeight,
            tintColor, tintBlendMode, autoMirror).apply {
            addGroup(pivotX = viewportWidth / 2, pivotY = viewportHeight / 2, scaleX = factor, scaleY = factor)
            appendGroup(root)
            clearGroup()
        }.build().also { synchronized(originals) { originals[it] = OpticalScale(source, factor) } }
    }
}

internal fun ImageVector.transformUnscaled(transform: (ImageVector) -> ImageVector): ImageVector {
    val previous = synchronized(originals) { originals[this] } ?: return transform(this)
    val next = transform(previous.source)
    return if (next === previous.source) this else next.scale(previous.factor)
}

internal fun ImageVector.withSemanticName(name: String): ImageVector =
    ImageVector.Builder(name, defaultWidth, defaultHeight, viewportWidth, viewportHeight,
        tintColor, tintBlendMode, autoMirror).apply { appendGroup(root) }.build()

private fun ImageVector.Builder.appendGroup(group: VectorGroup) {
    addGroup(group.name, group.rotation, group.pivotX, group.pivotY, group.scaleX, group.scaleY,
        group.translationX, group.translationY, group.clipPathData)
    for (node in group) when (node) {
        is VectorGroup -> appendGroup(node)
        is VectorPath -> addPath(node.pathData, node.pathFillType, node.name, node.fill, node.fillAlpha,
            node.stroke, node.strokeAlpha, node.strokeLineWidth, node.strokeLineCap, node.strokeLineJoin,
            node.strokeLineMiter, node.trimPathStart, node.trimPathEnd, node.trimPathOffset)
    }
    clearGroup()
}

/** 资源 Painter 使用与矢量相同的中心和缩放规则。 */
@Composable
fun Painter.scale(scale: Float): Painter {
    require(scale.isFinite() && scale >= 0f) { "Icon scale must be finite and non-negative" }
    if (scale == 1f) return this
    val source = this
    return remember(source, scale) {
        object : Painter() {
            override val intrinsicSize get() = source.intrinsicSize
            override fun DrawScope.onDraw() {
                scale(scale, pivot = center) { with(source) { draw(size) } }
            }
        }
    }
}
