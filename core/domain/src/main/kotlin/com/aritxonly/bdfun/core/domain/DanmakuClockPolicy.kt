package com.aritxonly.bdfun.core.domain

import kotlin.math.abs

enum class DanmakuClockAction { None, Seek, Sync }

fun resolveDanmakuClockAction(
    previousObservedMs: Long,
    currentMs: Long,
    playing: Boolean,
    elapsedSinceSyncMs: Long,
    seekThresholdMs: Long = 700L,
    syncIntervalMs: Long = 200L,
): DanmakuClockAction {
    if (previousObservedMs == Long.MIN_VALUE) return DanmakuClockAction.None
    if (abs(currentMs - previousObservedMs) > seekThresholdMs) return DanmakuClockAction.Seek
    if (playing && elapsedSinceSyncMs >= syncIntervalMs) return DanmakuClockAction.Sync
    return DanmakuClockAction.None
}
