package com.bytedance.danmaku.render.engine.render

/**
 * Real elapsed rendering time in nanoseconds, independent of frame rate and media playback speed.
 *
 * 120Hz 每帧间隔为 8.333ms：旧版毫秒整数计时会在 8ms / 9ms 之间交替跳变（单帧步长抖动 12.5%）。
 * 统一改为纳秒累积并保留毫秒读取兼容，确保 120Hz 高刷弹幕逐帧匀速平滑推进。
 */
internal class RenderClock {
    var timeNs: Long = 0L
        private set

    val timeMs: Long
        get() = timeNs / 1_000_000L

    private var lastTimestampNs: Long? = null

    fun resumeNs(nowNs: Long) {
        if (lastTimestampNs == null) lastTimestampNs = nowNs
    }

    fun advanceNs(nowNs: Long) {
        val previous = lastTimestampNs ?: return
        timeNs += (nowNs - previous).coerceAtLeast(0L)
        lastTimestampNs = maxOf(previous, nowNs)
    }

    fun pauseNs(nowNs: Long) {
        advanceNs(nowNs)
        lastTimestampNs = null
    }

    fun resume(nowMs: Long) = resumeNs(nowMs * 1_000_000L)

    fun advance(nowMs: Long) = advanceNs(nowMs * 1_000_000L)

    fun pause(nowMs: Long) = pauseNs(nowMs * 1_000_000L)

    fun reset() {
        timeNs = 0L
        lastTimestampNs = null
    }
}
