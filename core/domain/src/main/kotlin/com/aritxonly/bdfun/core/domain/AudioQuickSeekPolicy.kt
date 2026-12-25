package com.aritxonly.bdfun.core.domain

const val AUDIO_QUICK_SEEK_STEP_MS: Long = 15_000L
const val AUDIO_QUICK_SEEK_MERGE_WINDOW_MS: Long = 900L

/** 听视频快捷跳转结果：targetMs 为绝对目标位置，accumulatedDeltaMs 为连点窗口内累计偏移。 */
data class AudioQuickSeekOutcome(
    val targetMs: Long,
    val accumulatedDeltaMs: Long,
    val direction: Int,
)

/** 计算快捷跳转绝对位置，并按视频时长边界钳位。 */
fun computeAudioQuickSeekTarget(positionMs: Long, durationMs: Long, deltaMs: Long): Long {
    val raw = (positionMs.coerceAtLeast(0L) + deltaMs).coerceAtLeast(0L)
    return if (durationMs > 0L) raw.coerceAtMost(durationMs) else raw
}

/** 格式化快捷跳转浮动提示文案，例如「后退 15 秒」「前进 30 秒」。 */
fun formatAudioQuickSeekLabel(accumulatedDeltaMs: Long): String {
    val seconds = (kotlin.math.abs(accumulatedDeltaMs) / 1_000L).coerceAtLeast(1L)
    return if (accumulatedDeltaMs < 0L) "后退 $seconds 秒" else "前进 $seconds 秒"
}

/**
 * 听视频 ±15s 连点累加器：在合并窗口内同方向连点时，基于上一次目标位置继续叠加，
 * 避免播放器状态尚未回调时连点三次只跳一次的问题。
 */
class AudioQuickSeekAccumulator(
    private val mergeWindowMs: Long = AUDIO_QUICK_SEEK_MERGE_WINDOW_MS,
) {
    private var lastAtMs: Long = 0L
    private var lastDirection: Int = 0
    private var lastTargetMs: Long = 0L
    private var accumulatedDeltaMs: Long = 0L

    fun step(nowMs: Long, positionMs: Long, durationMs: Long, deltaMs: Long): AudioQuickSeekOutcome {
        val direction = when {
            deltaMs > 0L -> 1
            deltaMs < 0L -> -1
            else -> 0
        }
        val withinWindow = direction != 0 &&
            direction == lastDirection &&
            nowMs >= lastAtMs &&
            nowMs - lastAtMs <= mergeWindowMs
        val basePositionMs = if (withinWindow) lastTargetMs else positionMs
        val targetMs = computeAudioQuickSeekTarget(basePositionMs, durationMs, deltaMs)
        accumulatedDeltaMs = if (withinWindow) accumulatedDeltaMs + deltaMs else deltaMs
        lastAtMs = nowMs
        lastDirection = direction
        lastTargetMs = targetMs
        return AudioQuickSeekOutcome(targetMs, accumulatedDeltaMs, direction)
    }

    fun reset() {
        lastAtMs = 0L
        lastDirection = 0
        lastTargetMs = 0L
        accumulatedDeltaMs = 0L
    }
}
