package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoChapter
import kotlin.math.abs

/**
 * 根据视频总时长自适应计算横向全屏划动一整屏对应的 seek 跨度：
 * - 短视频（≤1 分钟）：10s ~ 视频总长 × 0.6；
 * - 中等视频（≤15 分钟）：总长 × 0.25，上限 120s；
 * - 长视频（>15 分钟）：封顶 150s（2.5 分钟），保证微调精度。
 */
fun computeHorizontalSeekDeltaMs(fraction: Float, durationMs: Long): Long {
    if (durationMs <= 0L) return 0L
    val span = when {
        durationMs <= 60_000L -> (durationMs * 0.6f).coerceAtLeast(10_000f).coerceAtMost(durationMs.toFloat())
        durationMs <= 900_000L -> (durationMs * 0.25f).coerceAtMost(120_000f)
        else -> 150_000f
    }
    return (fraction * span).toLong()
}

/**
 * 拖动进度条或全屏划动时，向上拖动超过阈值即进入「取消跳转」预备态；带回滞区防止边界抖动。
 */
fun isSeekCancelArmed(
    verticalDyPx: Float,
    thresholdPx: Float,
    currentlyArmed: Boolean,
): Boolean {
    if (thresholdPx <= 0f) return false
    return if (currentlyArmed) {
        verticalDyPx < -thresholdPx * 0.7f
    } else {
        verticalDyPx <= -thresholdPx
    }
}

/** 格式化拖动相对时间差（例如 `+00:15`、`-00:10`、`+1:02:05`、`+00:00`）。 */
fun formatSeekDelta(deltaMs: Long): String {
    val sign = if (deltaMs < 0L) "-" else "+"
    val totalSec = abs(deltaMs) / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        "$sign$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    } else {
        "$sign${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }
}

/** 查找目标时间点所属章节标题；无匹配或为空白时返回 null。 */
fun findChapterTitleAt(chapters: List<VideoChapter>, positionMs: Long): String? {
    if (chapters.isEmpty()) return null
    val match = chapters.firstOrNull { chapter ->
        positionMs >= chapter.startMs &&
            (chapter.endMs <= chapter.startMs || positionMs < chapter.endMs)
    } ?: chapters.lastOrNull { chapter -> positionMs >= chapter.startMs }
    return match?.title?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * 拖动进度条接近章节起点时做轻磁吸（例如 4dp 对应的比例半径），帮助精准对齐章节开头。
 */
fun snapSeekRatioToChapter(
    rawRatio: Float,
    durationMs: Long,
    chapters: List<VideoChapter>,
    snapRadiusRatio: Float,
): Float {
    val clamped = rawRatio.coerceIn(0f, 1f)
    if (durationMs <= 0L || chapters.isEmpty() || snapRadiusRatio <= 0f) return clamped
    var bestRatio: Float? = null
    var bestDistance = snapRadiusRatio
    for (chapter in chapters) {
        if (chapter.startMs <= 0L) continue
        val startRatio = (chapter.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val distance = abs(clamped - startRatio)
        if (distance <= bestDistance) {
            bestDistance = distance
            bestRatio = startRatio
        }
    }
    return bestRatio ?: clamped
}
