package com.aritxonly.bdfun.core.domain

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 进度条常规拖动刻度：累计移动约 [stepRatio] 的时长触发一次，与章节/空降边界无关。
 * 用累计位移而不是按绝对时间取整，避免停在刻度点附近抖动时连续触发。
 */
class SeekScrubTickTracker(
    private val stepRatio: Float = 0.01f,
    private val minIntervalMs: Long = 45L,
) {
    private var anchorMs: Long = Long.MIN_VALUE
    private var lastTickAtMs: Long = Long.MIN_VALUE
    private var blockedUntilMs: Long = Long.MIN_VALUE

    fun reset() {
        anchorMs = Long.MIN_VALUE
        lastTickAtMs = Long.MIN_VALUE
        blockedUntilMs = Long.MIN_VALUE
    }

    /** 拖动开始时以按下位置为基准，首次移动满一个刻度才触发。 */
    fun start(positionMs: Long) {
        anchorMs = positionMs.coerceAtLeast(0L)
        lastTickAtMs = Long.MIN_VALUE
        blockedUntilMs = Long.MIN_VALUE
    }

    /** 边界/吸附提示占用了这一刻的触感：重新对齐基准并短暂压住常规刻度，避免截断双段提示。 */
    fun suppress(positionMs: Long, nowMs: Long, holdMs: Long = 80L) {
        anchorMs = positionMs.coerceAtLeast(0L)
        lastTickAtMs = nowMs
        blockedUntilMs = nowMs + holdMs.coerceAtLeast(0L)
    }

    fun onScrub(currentMs: Long, durationMs: Long, nowMs: Long): Boolean {
        if (currentMs < 0L || durationMs <= 0L || stepRatio <= 0f) return false
        if (nowMs < blockedUntilMs) return false
        val stepMs = (durationMs * stepRatio.toDouble()).roundToLong().coerceAtLeast(1L)
        if (anchorMs == Long.MIN_VALUE) {
            anchorMs = currentMs
            return false
        }
        val delta = currentMs - anchorMs
        val steps = abs(delta) / stepMs
        if (steps <= 0L) return false
        if (lastTickAtMs != Long.MIN_VALUE && nowMs - lastTickAtMs < minIntervalMs) return false
        anchorMs += if (delta > 0L) steps * stepMs else -steps * stepMs
        lastTickAtMs = nowMs
        return true
    }
}
