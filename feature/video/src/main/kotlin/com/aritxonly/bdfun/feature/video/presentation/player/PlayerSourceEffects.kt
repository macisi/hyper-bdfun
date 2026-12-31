package com.aritxonly.bdfun.ui

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.feature.video.application.PlaybackContinuationStateHolder
import com.aritxonly.bdfun.feature.video.application.PlaybackWindowGate
import com.aritxonly.bdfun.feature.video.application.PlayerSourceCoordinator
import com.aritxonly.bdfun.feature.video.application.PlayerSourceDiagnostics
import com.aritxonly.bdfun.feature.video.application.PlayerSourceInitialState
import com.aritxonly.bdfun.feature.video.application.PlayerSourcePorts
import com.aritxonly.bdfun.feature.video.application.PlayerSourcePrepareSink
import com.aritxonly.bdfun.feature.video.application.PlayerSourceRequest
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import kotlinx.coroutines.flow.first

/** 在 VideoPlayerEntry 作用域内向下提供播放源协调器，避免跨越多层 12 参数上限。 */
val LocalPlayerSourceCoordinator = staticCompositionLocalOf<PlayerSourceCoordinator?> { null }

@Composable
internal fun rememberPlayerSourceCoordinator(
    playback: VideoPlaybackPlatform,
    slot: PortraitPlaybackSlot?,
    saved: HandedOffPlaybackState?,
    ui: VideoPlayerUiStateHolder,
    ports: PlayerEnginePorts,
    portraitMode: PortraitMode?,
    continuation: PlaybackContinuationStateHolder? = null,
): PlayerSourceCoordinator {
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestActivity by rememberUpdatedState(activity)
    val latestLifecycle by rememberUpdatedState(lifecycle)
    val latestPorts by rememberUpdatedState(ports)
    val latestPortraitMode by rememberUpdatedState(portraitMode)
    val latestContinuation by rememberUpdatedState(continuation)

    val coordinator = remember(playback, slot) {
        val initialState = if (saved != null) {
            PlayerSourceInitialState(
                preparedMediaKey = saved.mediaKey,
                preparedVideoUrl = saved.videoUrl,
                preparedAudioUrl = saved.audioUrl,
                renderedMediaKey = saved.mediaKey,
                audioPreference = saved.audioPreference,
                initialAudioFallbackActive = saved.audioFallbackActive,
            )
        } else {
            PlayerSourceInitialState(
                audioPreference = ports.settings.defaultAudioPreference(),
            )
        }
        val prepareSink = if (slot != null) {
            PlayerSourcePrepareSink { source, refresher -> slot.prepare(source, refresher) }
        } else {
            PlayerSourcePrepareSink { source, refresher -> playback.prepare(source, refresher) }
        }
        PlayerSourceCoordinator(
            playback = playback,
            ports = PlayerSourcePorts(
                userAgent = playback.userAgent,
                supportsDolbyAudio = playback.supportsDolbyAudio,
                progress = ports.progress,
                prepareSink = prepareSink,
                setVideoEnabled = playback::setVideoEnabled,
                compatibilityStream = { request -> latestPorts.compatibilityStream.resolve(request) },
                windowGate = PlaybackWindowGate { requestedAutoPlay ->
                    awaitEffectiveAutoPlay(latestActivity, latestLifecycle, playback, requestedAutoPlay)
                },
                autoPlay = { latestPorts.settings.autoPlay() },
                resumePlayback = { latestPorts.settings.resumePlayback() },
                speed = { ui.speed.floatValue },
                defaultAudioPreference = { latestPorts.settings.defaultAudioPreference() },
                diagnostics = PlayerSourceDiagnostics(
                    log = { tag, msg -> latestPorts.diagnostics.log(tag, msg) },
                    toast = { msg -> latestPorts.diagnostics.toast(msg) },
                    onTerminalError = { bvid ->
                        val mode = latestPortraitMode
                        if (mode?.active == true) mode.failedVideo = bvid
                    },
                ),
            ),
            parentScope = scope,
            initialState = initialState,
            continuationProvider = { latestContinuation },
        )
    }
    DisposableEffect(coordinator) {
        onDispose { coordinator.close() }
    }
    return coordinator
}

@Composable
fun BindPlayerSource(
    coordinator: PlayerSourceCoordinator,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder,
    onRefreshPlayInfo: (suspend () -> Pair<PlayInfo, () -> Unit>?)? = null,
) {
    val latestDetail by rememberUpdatedState(media.detail)
    val latestResumePositionMs by rememberUpdatedState(presentation.resumePositionMs)
    val latestOnRefreshPlayInfo by rememberUpdatedState(onRefreshPlayInfo)
    SideEffect {
        coordinator.updateAuxiliaryProviders(
            detail = { latestDetail },
            refreshPlayInfo = { latestOnRefreshPlayInfo },
        )
    }
    val bvid = media.bvid
    val cid = presentation.fullscreenInfo.currentCid
    val info = media.info
    val quality = media.quality
    val autoQuality = media.autoQuality
    val audioOnly by ui.fsAudioOnly
    LaunchedEffect(coordinator, bvid, cid, info, quality, autoQuality, audioOnly) {
        coordinator.sync(
            PlayerSourceRequest(
                bvid = bvid,
                cid = cid,
                info = info,
                quality = quality,
                autoQuality = autoQuality,
                audioOnly = audioOnly,
                resumePositionMs = latestResumePositionMs,
                detail = latestDetail,
            ),
        ).join()
    }
}

private suspend fun awaitEffectiveAutoPlay(
    activity: Activity?,
    lifecycle: Lifecycle,
    playback: PlaybackController,
    autoPlay: Boolean,
): Boolean? {
    if (activity?.isFinishing == true || activity?.isDestroyed == true) return null
    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
        !playback.refresh().playWhenReady && !lifecycle.awaitPlaybackWindow()
    ) {
        return null
    }
    if (activity?.isFinishing == true || activity?.isDestroyed == true) return null
    return autoPlay && (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || playback.refresh().playWhenReady)
}

private suspend fun Lifecycle.awaitPlaybackWindow(): Boolean =
    currentStateFlow.first { it == Lifecycle.State.RESUMED || it == Lifecycle.State.DESTROYED } ==
        Lifecycle.State.RESUMED
