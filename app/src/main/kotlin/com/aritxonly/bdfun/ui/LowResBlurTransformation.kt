package com.aritxonly.bdfun.ui

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation

/**
 * 听视频/听音乐背景专用的一次性低分辨率高斯近似模糊变换：
 * - 在 Coil 解码线程把图片缩到最大 [maxDim]（默认 96px）并做 2 遍可分离盒式模糊；
 * - 结果直接进入 Coil `MemoryCache`，渲染层无需挂载 `Modifier.blur(36.dp / 46.dp)` 实时 RenderEffect，
 *   横竖屏切换与全屏展开时 GPU 零重算、零额外纹理分配。
 */
internal class LowResBlurTransformation(
    private val maxDim: Int = PLAYER_BACKDROP_CACHE_SIZE,
    private val radius: Int = 5,
    private val passes: Int = 2,
) : Transformation() {
    override val cacheKey: String = "low_res_blur_${maxDim}_r${radius}_p${passes}"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val srcW = input.width.coerceAtLeast(1)
        val srcH = input.height.coerceAtLeast(1)
        val scale = (maxDim.toFloat() / maxOf(srcW, srcH)).coerceAtMost(1f)
        val dstW = (srcW * scale).toInt().coerceAtLeast(1)
        val dstH = (srcH * scale).toInt().coerceAtLeast(1)
        val soft = if (input.config == Bitmap.Config.HARDWARE) {
            input.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            input
        }
        val scaled = if (dstW != srcW || dstH != srcH || soft.config != Bitmap.Config.ARGB_8888) {
            Bitmap.createScaledBitmap(soft, dstW, dstH, true).let {
                if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, true)
            }
        } else {
            soft.copy(Bitmap.Config.ARGB_8888, true)
        }
        val pixels = IntArray(dstW * dstH)
        scaled.getPixels(pixels, 0, dstW, 0, 0, dstW, dstH)
        val temp = IntArray(dstW * dstH)
        val r = radius.coerceIn(1, 12)
        repeat(passes.coerceIn(1, 3)) {
            boxBlurPass(pixels, temp, dstW, dstH, r, horizontal = true)
            boxBlurPass(temp, pixels, dstW, dstH, r, horizontal = false)
        }
        scaled.setPixels(pixels, 0, dstW, 0, 0, dstW, dstH)
        return scaled
    }
}

private fun boxBlurPass(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val window = radius * 2 + 1
    val outer = if (horizontal) height else width
    val inner = if (horizontal) width else height
    for (o in 0 until outer) {
        var rSum = 0; var gSum = 0; var bSum = 0
        for (k in -radius..radius) {
            val idx = k.coerceIn(0, inner - 1)
            val px = src[if (horizontal) o * width + idx else idx * width + o]
            rSum += (px ushr 16) and 0xFF
            gSum += (px ushr 8) and 0xFF
            bSum += px and 0xFF
        }
        for (i in 0 until inner) {
            val outIndex = if (horizontal) o * width + i else i * width + o
            dst[outIndex] = (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
            val removeIdx = (i - radius).coerceIn(0, inner - 1)
            val addIdx = (i + radius + 1).coerceIn(0, inner - 1)
            val pRemove = src[if (horizontal) o * width + removeIdx else removeIdx * width + o]
            val pAdd = src[if (horizontal) o * width + addIdx else addIdx * width + o]
            rSum += ((pAdd ushr 16) and 0xFF) - ((pRemove ushr 16) and 0xFF)
            gSum += ((pAdd ushr 8) and 0xFF) - ((pRemove ushr 8) and 0xFF)
            bSum += (pAdd and 0xFF) - (pRemove and 0xFF)
        }
    }
}
