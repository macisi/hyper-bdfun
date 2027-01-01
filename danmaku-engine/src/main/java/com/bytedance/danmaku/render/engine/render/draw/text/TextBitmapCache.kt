package com.bytedance.danmaku.render.engine.render.draw.text

import android.graphics.Bitmap
import android.graphics.Typeface
import com.bytedance.danmaku.render.engine.control.DanmakuConfig
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil

internal data class TextBitmapCacheKey(
    val text: String,
    val textSize: Float,
    val textColor: Int,
    val strokeWidth: Float,
    val strokeColor: Int,
    val typeface: Typeface?,
    val includeFontPadding: Boolean,
    val isSelf: Boolean,
    val isUpOwner: Boolean,
    val hasUnderline: Boolean,
    val underlineWidth: Float,
    val underlineColor: Int,
    val underlineStrokeWidth: Float,
    val underlineStrokeColor: Int,
    val underlineMarginTop: Float,
    val measuredWidth: Float,
    val measuredHeight: Float,
) {
    companion object {
        fun from(item: TextData, text: String, config: DanmakuConfig, width: Float, height: Float) =
            TextBitmapCacheKey(
                text = text,
                textSize = item.textSize ?: config.text.size,
                textColor = item.textColor ?: config.text.color,
                strokeWidth = item.textStrokeWidth ?: config.text.strokeWidth,
                strokeColor = item.textStrokeColor ?: config.text.strokeColor,
                typeface = item.typeface ?: config.text.typeface,
                includeFontPadding = item.includeFontPadding ?: config.text.includeFontPadding,
                isSelf = item.isSelf,
                isUpOwner = item.isUpOwner,
                hasUnderline = item.hasUnderline,
                underlineWidth = if (item.hasUnderline) config.underline.width else 0f,
                underlineColor = if (item.hasUnderline) (item.textColor ?: config.underline.color) else 0,
                underlineStrokeWidth = if (item.hasUnderline) config.underline.strokeWidth else 0f,
                underlineStrokeColor = if (item.hasUnderline) config.underline.strokeColor else 0,
                underlineMarginTop = if (item.hasUnderline) config.underline.marginTop else 0f,
                measuredWidth = width,
                measuredHeight = height,
            )
    }
}

internal data class TextBitmapBounds(
    val bitmapWidth: Int,
    val bitmapHeight: Int,
    val leftPad: Int,
    val topPad: Int,
) {
    companion object {
        fun measure(
            key: TextBitmapCacheKey,
            baseContentWidth: Float,
            totalWidth: Float,
            height: Float,
        ): TextBitmapBounds {
            val strokePad = if (key.strokeWidth > 0f) ceil(key.strokeWidth / 2f).toInt() + 2 else 2
            val selfPadH = if (key.isSelf) ceil(height * 0.28f).toInt() + 2 else 0
            val selfPadV = if (key.isSelf) ceil(height * 0.06f).toInt() + 2 else 0
            val selfTrailing = if (key.isSelf) ceil((totalWidth - baseContentWidth).coerceAtLeast(0f)).toInt() else 0
            val underlineBottom = if (key.hasUnderline) {
                ceil((key.underlineMarginTop + key.underlineWidth + key.underlineStrokeWidth / 2f).coerceAtLeast(0f)).toInt() + 2
            } else {
                0
            }
            val leftPad = maxOf(strokePad, selfPadH)
            val rightPad = maxOf(strokePad, selfPadH + selfTrailing)
            val topPad = maxOf(strokePad, selfPadV)
            val bottomPad = maxOf(strokePad, selfPadV, underlineBottom)
            return TextBitmapBounds(
                bitmapWidth = ceil(baseContentWidth).toInt() + leftPad + rightPad,
                bitmapHeight = ceil(height).toInt() + topPad + bottomPad,
                leftPad = leftPad,
                topPad = topPad,
            )
        }
    }
}

/**
 * 弹幕预渲染位图预算池：限制单条与全局缓存字节上限，
 * 避免密集弹幕场景下为长文本或超高字号分配过大纹理。
 */
internal class TextBitmapCache(
    private val maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
    private val maxBitmapWidth: Int = DEFAULT_MAX_BITMAP_WIDTH,
    private val maxBitmapHeight: Int = DEFAULT_MAX_BITMAP_HEIGHT,
) {
    private val activeBytes = AtomicLong(0L)

    val currentBytes: Long
        get() = activeBytes.get()

    fun canCache(width: Int, height: Int): Boolean =
        width > 0 && height > 0 && width <= maxBitmapWidth && height <= maxBitmapHeight

    fun allocate(width: Int, height: Int): Bitmap? {
        if (!canCache(width, height)) return null
        val bytes = width.toLong() * height.toLong() * BYTES_PER_PIXEL
        if (!reserveBytes(bytes)) return null
        val bitmap = runCatching {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        }.getOrNull()
        if (bitmap == null) {
            activeBytes.addAndGet(-bytes)
            return null
        }
        return bitmap
    }

    fun release(bitmap: Bitmap?) {
        if (bitmap == null) return
        val bytes = bitmap.width.toLong() * bitmap.height.toLong() * BYTES_PER_PIXEL
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
        if (bytes > 0L) {
            activeBytes.updateAndGet { current -> (current - bytes).coerceAtLeast(0L) }
        }
    }

    private fun reserveBytes(bytes: Long): Boolean {
        while (true) {
            val current = activeBytes.get()
            if (current + bytes > maxTotalBytes) return false
            if (activeBytes.compareAndSet(current, current + bytes)) return true
        }
    }

    internal companion object {
        const val DEFAULT_MAX_TOTAL_BYTES = 16L * 1024L * 1024L
        const val DEFAULT_MAX_BITMAP_WIDTH = 2048
        const val DEFAULT_MAX_BITMAP_HEIGHT = 256
        private const val BYTES_PER_PIXEL = 4L

        val shared = TextBitmapCache()
    }
}
