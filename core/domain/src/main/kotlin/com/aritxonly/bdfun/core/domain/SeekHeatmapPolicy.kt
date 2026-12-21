package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.DanmakuItem
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 基于弹幕时间戳密度生成平滑归一化的高能波峰曲线（不加权重）。
 *
 * 有效弹幕不足 [minDanmakuCount] 条时返回空列表，避免稀疏弹幕出现突兀尖刺。
 */
fun buildDanmakuHeatmap(
    danmaku: List<DanmakuItem>,
    durationMs: Long,
    bucketCount: Int = 48,
    minDanmakuCount: Int = 12,
): List<Float> {
    if (durationMs <= 0L || bucketCount <= 0 || danmaku.isEmpty()) return emptyList()
    val counts = IntArray(bucketCount)
    var validCount = 0
    for (item in danmaku) {
        val timeMs = item.timeMs
        if (timeMs !in 0L..durationMs) continue
        val bucket = ((timeMs.toDouble() / durationMs) * bucketCount)
            .toInt()
            .coerceIn(0, bucketCount - 1)
        counts[bucket]++
        validCount++
    }
    if (validCount < minDanmakuCount) return emptyList()

    val smoothed = FloatArray(bucketCount)
    var maxVal = 0f
    for (i in 0 until bucketCount) {
        val prev = counts[(i - 1).coerceAtLeast(0)]
        val curr = counts[i]
        val next = counts[(i + 1).coerceAtMost(bucketCount - 1)]
        val s = prev * 0.2f + curr * 0.6f + next * 0.2f
        smoothed[i] = s
        if (s > maxVal) maxVal = s
    }
    if (maxVal <= 0f) return emptyList()

    return List(bucketCount) { i ->
        sqrt((smoothed[i] / maxVal).coerceIn(0f, 1f))
    }
}

/** 将倍速吸附到 0.05× 刻度，并规避二进制浮点尾数误差。 */
fun snapPlaybackSpeed(
    raw: Float,
    min: Float = 0.25f,
    max: Float = 3.0f,
    step: Float = 0.05f,
): Float {
    val safe = if (raw.isFinite()) raw else 1f
    val clamped = safe.coerceIn(min, max)
    val snapped = ((clamped / step).roundToInt() * step).coerceIn(min, max)
    return (snapped * 100f).roundToInt() / 100f
}
