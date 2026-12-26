package com.aritxonly.bdfun.core.domain

import kotlin.math.PI
import kotlin.math.cos

const val SLEEP_TIMER_FADE_OUT_MS = 15_000L
val SLEEP_TIMER_PRESET_MINUTES = listOf(15, 30, 60)

/** 定时关闭模式。 */
enum class SleepTimerMode {
    Off,
    Countdown,
    AfterCurrentTrack,
    AfterCurrentPart,
}

/** 进程级定时关闭状态快照，前后台切换与退出页后保持生效。 */
data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.Off,
    val deadlineMs: Long = 0L,
) {
    fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean = when (mode) {
        SleepTimerMode.Off -> false
        SleepTimerMode.Countdown -> deadlineMs > nowMs
        SleepTimerMode.AfterCurrentTrack, SleepTimerMode.AfterCurrentPart -> true
    }

    fun remainingMs(nowMs: Long = System.currentTimeMillis()): Long = when (mode) {
        SleepTimerMode.Countdown -> (deadlineMs - nowMs).coerceAtLeast(0L)
        else -> 0L
    }

    fun remainingMinutesCeil(nowMs: Long = System.currentTimeMillis()): Int {
        val left = remainingMs(nowMs)
        return if (left <= 0L) 0 else ((left + 59_999L) / 60_000L).toInt()
    }

    fun summaryLabel(nowMs: Long = System.currentTimeMillis()): String = when (mode) {
        SleepTimerMode.Off -> "不开启"
        SleepTimerMode.AfterCurrentTrack -> "播完当前这首"
        SleepTimerMode.AfterCurrentPart -> "播完当前分 P"
        SleepTimerMode.Countdown -> {
            val left = remainingMs(nowMs)
            when {
                left <= 0L -> "不开启"
                left < 60_000L -> "<1分钟"
                else -> "${remainingMinutesCeil(nowMs)}分钟"
            }
        }
    }
}

/**
 * 定时关闭渐弱音量曲线：最后 [fadeDurationMs]（默认 15s）内按余弦缓降，
 * 避免睡前听歌突然断声或线性突变太生硬。
 */
fun resolveSleepTimerFadeVolume(
    remainingMs: Long,
    fadeDurationMs: Long = SLEEP_TIMER_FADE_OUT_MS,
): Float {
    if (fadeDurationMs <= 0L) return if (remainingMs <= 0L) 0f else 1f
    if (remainingMs <= 0L) return 0f
    if (remainingMs >= fadeDurationMs) return 1f
    val ratio = (remainingMs.toDouble() / fadeDurationMs.toDouble()).coerceIn(0.0, 1.0)
    return ((1.0 - cos(ratio * PI)) * 0.5).toFloat().coerceIn(0f, 1f)
}

/** 判断曲目播完时是否应当触发定时停止。 */
fun shouldStopAfterPlaybackEnded(
    state: SleepTimerState,
    hasNextPart: Boolean,
): Boolean = when (state.mode) {
    SleepTimerMode.AfterCurrentPart -> true
    SleepTimerMode.AfterCurrentTrack -> !hasNextPart
    SleepTimerMode.Off, SleepTimerMode.Countdown -> false
}
