package com.aritxonly.teakui.icons.lucide

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/** 图标按需解析，两个字重各自缓存最近使用的图形。未引用的扩展属性可由 R8 移除。 */
open class LucideCatalog private constructor(
    private val weight: Int,
    private val recent: LinkedHashMap<String, ImageVector>,
) {
    private constructor(weight: Int) : this(weight, LinkedHashMap(64, .75f, true))

    /** 固定主题的图标目录和对应字重复用同一缓存。 */
    protected constructor(catalog: LucideCatalog) : this(catalog.weight, catalog.recent)

    internal fun vector(name: String, geometry: String, viewport: Int = 24, filled: Boolean = false): ImageVector =
        synchronized(recent) {
            recent[name]?.let { return@synchronized it }
            val size = viewport.toFloat()
            val builder = ImageVector.Builder(name, 24.dp, 24.dp, size, size)
            if (filled) {
                builder.group(pivotX = size / 2, pivotY = size / 2, scaleX = .92f, scaleY = .92f) {
                    addGeometry(geometry)
                }
            } else builder.addGeometry(geometry)
            builder.build().also {
                synchronized(sources) { sources[it] = Source(name, geometry, viewport, filled) }
                recent[name] = it
                if (recent.size > 128) recent.remove(recent.keys.first())
            }
        }

    private fun ImageVector.Builder.addGeometry(geometry: String) {
        for (record in geometry.lineSequence()) {
            val paint = LayerPaint.valueOf(record.substringBefore(' '))
            val opacity = if (paint.translucent) .15f else 1f
            val width = when {
                paint.outline -> if (weight < 400) 1.75f * weight / 400f else 1.75f + (weight - 400) * .00275f
                weight > 400 && !paint.translucent -> (weight - 400) * .002f
                else -> 0f
            }
            addPath(
                pathData = PathParser().parsePathString(record.substringAfter(' ')).toNodes(),
                fill = if (paint == LayerPaint.Stroke) null else Ink,
                fillAlpha = opacity,
                stroke = if (width > 0f) Ink else null,
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = if (paint.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            )
        }
    }

    companion object {
        val Regular = LucideCatalog(400)
        val Bold = LucideCatalog(600)
        private data class Source(val name: String, val geometry: String, val viewport: Int, val filled: Boolean)
        private val sources = java.util.WeakHashMap<ImageVector, Source>()
        private val weights = LinkedHashMap<Int, LucideCatalog>(8, .75f, true)

        /** 根据原始几何重新绘制，重复切换权重不会累积描边。 */
        fun withWeight(vector: ImageVector, weight: Int): ImageVector {
            require(weight in 1..1000)
            val source = synchronized(sources) { sources[vector] } ?: return vector
            val catalog = when (weight) {
                400 -> Regular
                600 -> Bold
                else -> synchronized(weights) {
                    weights.getOrPut(weight) { LucideCatalog(weight) }.also {
                        if (weights.size > 8) weights.remove(weights.keys.first())
                    }
                }
            }
            return catalog.vector(source.name, source.geometry, source.viewport, source.filled)
        }

        private val Ink = SolidColor(Color.Black)
    }
}

private enum class LayerPaint(
    val outline: Boolean = false,
    val translucent: Boolean = false,
    val evenOdd: Boolean = false,
) {
    Stroke(outline = true),
    FillStroke(outline = true),
    Fill,
    EvenOdd(evenOdd = true),
    Duotone(translucent = true),
    DuotoneEvenOdd(translucent = true, evenOdd = true),
}
