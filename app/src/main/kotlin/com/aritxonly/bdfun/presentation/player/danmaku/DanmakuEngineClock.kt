package com.aritxonly.bdfun.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.aritxonly.bdfun.core.domain.DanmakuClockAction
import com.aritxonly.bdfun.core.domain.resolveDanmakuClockAction


internal const val SYNC_INTERVAL_MS = 200L
internal const val SEEK_THRESHOLD_MS = 700L
@Composable
internal fun BindDanmakuEngineClock(
    engine: com.android.purebilibili.danmaku.engine.DanmakuEngine,
    playing: Boolean,
    positionMs: () -> Long,
    danmakuCid: Long = 0L,
) {
    // 播放器进度是唯一的时钟来源：lastObservedMs 跨 playing 抖动保留，避免 seek 缓冲期间丢失跳变差值。
    val readPosition by rememberUpdatedState(positionMs)
    val lastObservedMs = remember(engine, danmakuCid) { mutableLongStateOf(Long.MIN_VALUE) }
    LaunchedEffect(engine, playing, danmakuCid) {
        var lastSyncAtMs = SystemClock.elapsedRealtime()
        snapshotFlow { readPosition().coerceAtLeast(0L) }.collect { current ->
            val nowMs = SystemClock.elapsedRealtime()
            val action = resolveDanmakuClockAction(
                previousObservedMs = lastObservedMs.longValue,
                currentMs = current,
                playing = playing,
                elapsedSinceSyncMs = nowMs - lastSyncAtMs,
                seekThresholdMs = SEEK_THRESHOLD_MS,
                syncIntervalMs = SYNC_INTERVAL_MS,
            )
            when (action) {
                DanmakuClockAction.Seek -> {
                    engine.seekTo(current)
                    lastSyncAtMs = nowMs
                }
                DanmakuClockAction.Sync -> {
                    engine.synchronizeTo(current)
                    lastSyncAtMs = nowMs
                }
                DanmakuClockAction.None -> Unit
            }
            lastObservedMs.longValue = current
        }
    }
}
