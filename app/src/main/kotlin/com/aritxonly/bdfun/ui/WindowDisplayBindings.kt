package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.application.PlaybackDisplaySpec
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.VideoSurfaceFrameRatePort
import com.aritxonly.bdfun.core.domain.decideHdrWindow
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 将在线播放页的 VRR、Surface 锁频与 HDR 租约统一提交到单窗口协调器，
 * 并直接返回当前生效的 HDR 弹幕防刺眼透明度系数。
 */
@Composable
internal fun BindOnlinePlayerWindowDisplay(
    playback: VideoPlaybackPlatform,
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
    audioOnly: Boolean,
    outputMode: PlaybackVideoOutputMode,
    danmakuActive: Boolean = false,
    highRefreshDanmaku: Boolean,
    fallbackVideoFps: Float,
    enabled: Boolean,
): Float {
    val coordinator = LocalWindowDisplayCoordinator.current ?: return decideHdrWindow(
        isHdr = !audioOnly && outputMode == PlaybackVideoOutputMode.Hdr,
        isDolbyVision = !audioOnly && outputMode == PlaybackVideoOutputMode.DolbyVision,
        fullscreen = fullscreen,
    ).danmakuAlphaScale

    val lease = remember(coordinator) { coordinator.acquirePlaybackLease() }
    DisposableEffect(lease) { onDispose(lease::close) }

    LaunchedEffect(
        lease, playback, ui, fullscreen, audioOnly, outputMode, danmakuActive, highRefreshDanmaku, fallbackVideoFps, enabled,
    ) {
        var lastTick = ui.interactionTick.intValue
        val uiFlow = snapshotFlow {
            Triple(ui.interactionTick.intValue, playerControlsOpen(ui), ui.playerViewRef.value)
        }
        val playingFlow = playback.state.map { it.playing }.distinctUntilChanged()
        combine(uiFlow, playingFlow, playback.videoFrameRate) { (tick, controlsOpen, output), playing, fps ->
            val effectiveFps = if (fps > 0f) fps else fallbackVideoFps
            Triple(
                tick,
                output?.surfaceFrameRatePort,
                PlaybackDisplaySpec(
                    enabled = enabled,
                    fullscreen = fullscreen,
                    playing = playing,
                    controlsOpen = controlsOpen,
                    audioOnly = audioOnly,
                    videoFps = effectiveFps,
                    danmakuActive = danmakuActive,
                    highRefreshDanmaku = highRefreshDanmaku,
                    outputMode = outputMode,
                ),
            )
        }.collect { (tick, surfacePort, spec) ->
            lease.attachSurface(surfacePort)
            if (tick != lastTick) {
                lastTick = tick
                lease.bumpInteraction()
            }
            lease.update(spec)
        }
    }
    return coordinator.state.collectAsStateWithLifecycle().value.danmakuAlphaScale
}

/** 将通用播放页（如本地视频）的 VRR、Surface 锁频与 HDR 租约接入同一单窗口协调器。 */
@Composable
internal fun BindPlaybackWindowDisplay(
    spec: PlaybackDisplaySpec,
    interactionTick: Int,
    surfacePort: VideoSurfaceFrameRatePort?,
) {
    val coordinator = LocalWindowDisplayCoordinator.current ?: return
    val lease = remember(coordinator) { coordinator.acquirePlaybackLease(spec, surfacePort) }
    val mountedTick = remember(lease) { intArrayOf(interactionTick) }
    DisposableEffect(lease) { onDispose(lease::close) }

    LaunchedEffect(lease, surfacePort) {
        lease.attachSurface(surfacePort)
    }
    LaunchedEffect(lease, interactionTick) {
        if (interactionTick != mountedTick[0]) {
            mountedTick[0] = interactionTick
            lease.bumpInteraction()
        }
    }
    LaunchedEffect(lease, spec) {
        lease.update(spec)
    }
}

/** 控件、面板、拖动任一可见都算「正在操作」，此时提升窗口帧率以保证交互跟手。 */
internal fun playerControlsOpen(ui: VideoPlayerUiStateHolder): Boolean =
    ui.controlsVisible.value || ui.speedMenu.value || ui.qualityMenu.value ||
        ui.halfMoreOpen.value || ui.fsInputOpen.value || ui.fsScrubbing.value ||
        ui.fsPanel.value != FullscreenPanel.None
