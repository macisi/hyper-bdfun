package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.domain.HotDanmakuTimeline
import com.aritxonly.bdfun.core.domain.HotDanmakuWindow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

@Composable
fun BindPlayerHotDanmaku(
    playback: PlaybackController,
    danmakuVisible: Boolean,
    ui: VideoPlayerUiStateHolder,
) {
    val danmaku by ui.danmakuHit.filteredSnapshot
    val leadMs by ui.danmakuHit.hotReservationLeadMs
    val timeline = if (danmakuVisible) remember(danmaku) { HotDanmakuTimeline(danmaku) } else null
    LaunchedEffect(playback, timeline, leadMs) {
        if (timeline == null || timeline.isEmpty) {
            ui.hotDanmaku.value = HotDanmakuWindow()
            return@LaunchedEffect
        }
        // 保持原来 250ms 一档的节奏，但只读位置：不再依赖播放状态的发布频率。
        var lastBucket = Long.MIN_VALUE
        // 暂停时只响应跳转，避免停在同一帧仍持续查询播放器。
        playback.state.map { if (it.playing) null else it.positionMs / 250L }
            .distinctUntilChanged().collectLatest { pausedBucket ->
                do {
                    val position = playback.currentPositionMs().coerceAtLeast(0L)
                    val bucket = position / 250L
                    if (bucket != lastBucket) {
                        lastBucket = bucket
                        ui.hotDanmaku.value = timeline.windowAt(position, leadMs)
                    }
                    if (pausedBucket != null) break
                    kotlinx.coroutines.delay(250L)
                } while (true)
            }
    }

}

@Composable
fun BindPlayerDanmakuClock(
    playback: PlaybackController,
    playing: Boolean,
    danmakuVisible: Boolean,
    ui: VideoPlayerUiStateHolder,
    danmakuCid: Long = 0L,
    highFrequencyClock: Boolean = false,
) {
    val boosting by ui.boosting
    val boostSpeed by ui.boostSpeed
    val speed by ui.speed
    // 换集要重启时钟：lastMs 还停在上一集进度时，新集弹幕会按旧时间铺进窗口。
    LaunchedEffect(playing, danmakuVisible, danmakuCid, highFrequencyClock) {
        if (!playing || !danmakuVisible) return@LaunchedEffect
        if (!highFrequencyClock) {
            // 普通弹幕层拥有独立的 RenderClock 与 Choreographer 节奏，每 200ms 同步一次进度纠偏即可，免去 120Hz 空转。
            while (true) {
                ui.frameMs.longValue = playback.currentPositionMs().coerceAtLeast(0L)
                kotlinx.coroutines.delay(200L)
            }
        }
        var lastEmitNs = 0L
        val frameIntervalNs = 16_666_667L // 弹幕最多 60 帧，降低 120Hz 下的无效重绘
        // 只读播放器位置：不走 refresh()，不再每秒 60 次发布播放状态、惊动整棵界面。
        var lastMs = playback.currentPositionMs()
        var lastActualMs = lastMs
        while (true) {
            withFrameNanos { frameTimeNs ->
                if (lastEmitNs == 0L) {
                    lastMs = playback.currentPositionMs()
                    lastActualMs = lastMs
                    ui.frameMs.longValue = lastMs
                    lastEmitNs = frameTimeNs
                } else if (frameTimeNs - lastEmitNs >= frameIntervalNs) {
                    val deltaMs = (frameTimeNs - lastEmitNs) / 1_000_000.0
                    // 用界面上的目标倍速，而不是等播放器内部慢慢生效的倍速，
                    // 这样长按加速/松开恢复时弹幕会立刻跟着变，不会晚半拍。
                    val rate = if (boosting) boostSpeed else speed
                    val predicted = lastMs + (deltaMs * rate).toLong()
                    val actual = playback.currentPositionMs()
                    val error = actual - predicted
                    lastMs = if (shouldSnapDanmakuFrame(lastActualMs, actual, error)) {
                        // 播放器读数发生跳变时立即跟随，不把 seek 当作普通时钟抖动。
                        actual
                    } else {
                        // 小偏差每次最多修正 4ms，避免画面一卡一卡。
                        predicted + error.coerceIn(-4L, 4L)
                    }
                    lastActualMs = actual
                    ui.frameMs.longValue = lastMs
                    lastEmitNs = frameTimeNs
                }
            }
        }
    }

}

internal fun shouldSnapDanmakuFrame(previousActual: Long, actual: Long, predictionError: Long): Boolean =
    abs(actual - previousActual) > 700L || abs(predictionError) > 600L
