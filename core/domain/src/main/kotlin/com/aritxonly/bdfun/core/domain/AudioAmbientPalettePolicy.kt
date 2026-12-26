package com.aritxonly.bdfun.core.domain

import kotlin.math.abs
import kotlin.math.pow

/** 听视频/听歌封面主色调氛围光三色模型（ARGB 整数，纯 Kotlin 零平台依赖）。 */
data class AudioAmbientPalette(
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val accentArgb: Int,
)

val DefaultAudioAmbientPalette = AudioAmbientPalette(
    primaryArgb = 0xFF1D243C.toInt(),
    secondaryArgb = 0xFF281B33.toInt(),
    accentArgb = 0xFF8C5378.toInt(),
)

/**
 * 从缩略图像素中提取低眩光深暗氛围主色、次色与高光点缀色，
 * 确保前景纯白文字对比度稳定达到 WCAG AA（>= 4.5:1）。
 */
fun extractAudioAmbientPalette(pixels: IntArray): AudioAmbientPalette {
    if (pixels.isEmpty()) return DefaultAudioAmbientPalette
    val bins = FloatArray(12)
    val hueSums = FloatArray(12)
    val satSums = FloatArray(12)
    var validCount = 0
    for (pixel in pixels) {
        val alpha = (pixel ushr 24) and 0xFF
        if (alpha < 128) continue
        val r = (pixel ushr 16) and 0xFF
        val g = (pixel ushr 8) and 0xFF
        val b = pixel and 0xFF
        val hsv = rgbToHsv(r, g, b)
        val sat = hsv[1]
        val value = hsv[2]
        // 过滤极端黑/白与近灰像素，避免把黑边或白字算成主色。
        if (value < 0.08f || value > 0.96f || sat < 0.12f) continue
        val bucket = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
        val weight = (0.35f + sat) * (0.4f + (1f - abs(value - 0.52f)))
        bins[bucket] += weight
        hueSums[bucket] += hsv[0] * weight
        satSums[bucket] += sat * weight
        validCount++
    }
    if (validCount == 0) return DefaultAudioAmbientPalette
    var primaryBucket = 0
    for (i in 1 until bins.size) {
        if (bins[i] > bins[primaryBucket]) primaryBucket = i
    }
    val primaryWeight = bins[primaryBucket].coerceAtLeast(0.001f)
    val primaryHue = (hueSums[primaryBucket] / primaryWeight).rem(360f).let { if (it < 0f) it + 360f else it }
    val primarySat = (satSums[primaryBucket] / primaryWeight)

    var secondaryBucket = -1
    var bestSecondaryScore = 0f
    for (i in bins.indices) {
        val distance = minOf(abs(i - primaryBucket), 12 - abs(i - primaryBucket))
        if (distance < 2 || bins[i] <= 0f) continue
        if (bins[i] > bestSecondaryScore) {
            bestSecondaryScore = bins[i]
            secondaryBucket = i
        }
    }
    val secondaryHue: Float
    val secondarySat: Float
    if (secondaryBucket >= 0 && bestSecondaryScore >= primaryWeight * 0.22f) {
        secondaryHue = (hueSums[secondaryBucket] / bestSecondaryScore).rem(360f)
        secondarySat = (satSums[secondaryBucket] / bestSecondaryScore)
    } else {
        // 单一色相封面自动邻近偏移 +42°，形成层次感且不冲突。
        secondaryHue = (primaryHue + 42f) % 360f
        secondarySat = (primarySat * 0.88f)
    }

    val primaryArgb = hsvToArgb(
        h = primaryHue,
        s = primarySat.coerceIn(0.42f, 0.68f),
        v = 0.30f,
    )
    val secondaryArgb = hsvToArgb(
        h = secondaryHue,
        s = secondarySat.coerceIn(0.36f, 0.60f),
        v = 0.24f,
    )
    val accentArgb = hsvToArgb(
        h = primaryHue,
        s = primarySat.coerceIn(0.48f, 0.72f),
        v = 0.56f,
    )
    return AudioAmbientPalette(
        primaryArgb = primaryArgb,
        secondaryArgb = secondaryArgb,
        accentArgb = accentArgb,
    )
}

/** 计算给定 ARGB 背景色相对纯白的 WCAG 对比度（1.0..21.0）。 */
fun contrastRatioWithWhite(argb: Int): Double {
    val lum = relativeLuminance(argb)
    return (1.0 + 0.05) / (lum + 0.05)
}

private fun relativeLuminance(argb: Int): Double {
    fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    val r = linear((argb ushr 16) and 0xFF)
    val g = linear((argb ushr 8) and 0xFF)
    val b = linear(argb and 0xFF)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

private fun rgbToHsv(r: Int, g: Int, b: Int): FloatArray {
    val rf = r / 255f
    val gf = g / 255f
    val bf = b / 255f
    val max = maxOf(rf, gf, bf)
    val min = minOf(rf, gf, bf)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == rf -> 60f * (((gf - bf) / delta).let { if (it < 0f) it + 6f else it })
        max == gf -> 60f * (((bf - rf) / delta) + 2f)
        else -> 60f * (((rf - gf) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it % 360f }
    val sat = if (max == 0f) 0f else delta / max
    return floatArrayOf(hue, sat, max)
}

private fun hsvToArgb(h: Float, s: Float, v: Float): Int {
    val hue = ((h % 360f) + 360f) % 360f
    val c = v * s
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = v - c
    val (rf, gf, bf) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val r = ((rf + m) * 255f).toInt().coerceIn(0, 255)
    val g = ((gf + m) * 255f).toInt().coerceIn(0, 255)
    val b = ((bf + m) * 255f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
