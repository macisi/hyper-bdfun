package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackFailure
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.PlaybackRecoveryAction
import com.aritxonly.bdfun.core.domain.selectPlaybackRecovery

@Composable
fun BindPlayerObserver(
    playback: PlaybackController,
    media: VideoMediaInput,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder, page: PlayerPageHost,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository,
    exit: PlayerExitHooks, diagnostics: PlayerDiagnostics,
) {
    val bvid = media.bvid
    val info = media.info
    val quality = media.quality
    val latestBvid by rememberUpdatedState(bvid)
    val onPlayStateChanged = actions.transport.onPlayStateChanged
    var controlsVisible by ui.controlsVisible
    val latestInfo by rememberUpdatedState(info)
    val latestQuality by rememberUpdatedState(quality)
    val slot = LocalPortraitSlot.current
    val portraitMode = LocalPortraitMode.current
    val activity = LocalContext.current as? android.app.Activity
    LaunchedEffect(playback) {
        var wasFallback = ui.initialAudioFallbackActive || playback.audioFallbackActive.value
        playback.audioFallbackActive.collect { nowFallback ->
            if (!wasFallback && nowFallback) {
                ui.audioPreference.value = PlaybackAudioPreference.Standard
                com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls(
                    latestQuality, latestInfo, ui.usingOriginal.value, ui.usingFallback.value,
                    supportsDolbyAudio = false, audioPreference = PlaybackAudioPreference.Standard,
                )?.audioUrl?.let { ui.preparedAudioUrl.value = it }
                diagnostics.toast("当前设备无损音轨解码异常，已自动切换至标准音质")
            }
            wasFallback = nowFallback
        }
    }
    DisposableEffect(playback) {
        slot?.attach()
        val listener = object : PlaybackController.Listener {
            override fun onRenderedFirstFrame() {
                ui.renderedMediaKey.value = ui.preparedMediaKey.value
                diagnostics.log(
                    "PLAYER",
                    "first-frame bvid=$bvid q=${latestQuality?.id}",
                )
            }

            override fun onPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && activity != null) page.pauseOtherPages(activity)
                onPlayStateChanged(isPlaying)
                if (isPlaying && portraitMode?.active == true) {
                    portraitMode.consecutiveFailures = 0
                    portraitMode.failedVideo = null
                }
            }

            override fun onPhaseChanged(state: PlaybackPhase) {
                if (state == PlaybackPhase.Buffering || state == PlaybackPhase.Ready) {
                    diagnostics.log(
                        "PLAYER",
                        "state=${if (state == PlaybackPhase.Buffering) "buffering" else "ready"} " +
                            "bvid=$bvid q=${latestQuality?.id}",
                    )
                }
                if (state == PlaybackPhase.Ready) {
                    playback.acknowledgeEnd()
                }
                if (state == PlaybackPhase.Ended) {
                    page.setPendingResume(null)
                    controlsVisible = true
                    page.controlsVisible = true
                }
            }

            override fun onError(error: PlaybackFailure) {
                val terminal = handlePlayerError(diagnostics.toast, error, latestQuality, latestInfo, ui, diagnostics.log)
                if (terminal && portraitMode?.active == true) portraitMode.failedVideo = latestBvid
            }
        }
        playback.addListener(listener)
        onDispose {
            disposeObservedPlayback(playback, listener, latestBvid, ui, progress, exit, diagnostics, slot)
        }
    }

}

private fun disposeObservedPlayback(
    playback: PlaybackController,
    listener: PlaybackController.Listener,
    bvid: String,
    ui: VideoPlayerUiStateHolder,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository,
    exit: PlayerExitHooks,
    diagnostics: PlayerDiagnostics,
    slot: PortraitPlaybackSlot?,
) {
    if (exit.resumePlayback()) {
        runCatching {
            val tick = playback.refresh()
            ui.preparedMediaKey.value?.split(":")?.let { key ->
                progress.save(key[0], key.getOrNull(1)?.toLongOrNull() ?: 0L, tick.positionMs, tick.durationMs)
            }
        }
    }
    playback.removeListener(listener)
    val continueOnExit = exit.continueAfterVideoExit()
    val shouldHandOff = exit.shouldHandOff(playback)
    val phase = playback.refresh().phase
    val handOff = continueOnExit && shouldHandOff && phase != PlaybackPhase.Idle
    diagnostics.log(
        "VIDEO_EXIT",
        "onDispose bvid=$bvid continueOnExit=$continueOnExit shouldHandOff=$shouldHandOff " +
            "phase=$phase handOff=$handOff hasSlot=${slot != null}",
    )
    if (handOff) {
        // 页面正常关闭，但播放器继续活着：系统一镜到底退出动画照常播。
        diagnostics.log("VIDEO_EXIT", "onDispose->adopt bvid=$bvid audioOnly=${ui.fsAudioOnly.value}")
        exit.adoptWithState(
            playback,
            HandedOffPlaybackState(
                bvid = bvid,
                mediaKey = ui.preparedMediaKey.value,
                videoUrl = ui.preparedVideoUrl.value,
                audioUrl = ui.preparedAudioUrl.value,
                audioOnly = ui.fsAudioOnly.value,
                singleTrackPlay = ui.fsAudioSingleTrackPlay.value,
                loopMode = ui.fsLoopMode.intValue,
                speed = ui.speed.floatValue,
                audioPreference = ui.audioPreference.value,
                audioFallbackActive = playback.audioFallbackActive.value,
                audioAutoPlayOverride = ui.fsAudioAutoPlayOverride.value,
                listenListSelection = ui.listenListSelection.value,
            ),
        )
    } else {
        diagnostics.log("VIDEO_EXIT", "onDispose->release bvid=$bvid release=${slot == null}")
        exit.cancelHandOff(playback)
        if (slot == null) playback.release()
    }
    slot?.detach(handOff)
}

private fun handlePlayerError(
    toast: (String) -> Unit,
    error: PlaybackFailure,
    latestQuality: com.aritxonly.bdfun.core.model.video.Quality?,
    latestInfo: com.aritxonly.bdfun.core.model.video.PlayInfo?,
    ui: VideoPlayerUiStateHolder,
    log: (String, String) -> Unit,
): Boolean {
    var usingOriginal by ui.usingOriginal
    var usingFallback by ui.usingFallback
    log(
        "PLAYER",
        "error code=${error.code} q=${latestQuality?.id} " +
            "usingOriginal=$usingOriginal usingFallback=$usingFallback " +
            "message=${error.message?.take(300)}",
    )
    if (com.aritxonly.bdfun.core.domain.isTransientPlaybackNetworkFailure(error.code)) {
        toast("网络连接中断，请检查网络后重试")
        return true
    }
    // 原始音视频地址与当前地址相同时，重复 prepare 会被去重，直接进入兼容流恢复。
    val sameSource = com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls(
        latestQuality, latestInfo, true, false,
    ) == com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls(latestQuality, latestInfo, false, false)
    when (selectPlaybackRecovery(latestQuality, latestInfo, usingOriginal || sameSource, usingFallback)) {
        PlaybackRecoveryAction.RetryOriginal -> usingOriginal = true
        PlaybackRecoveryAction.RetryFallback -> {
            usingFallback = true
            toast("当前清晰度播放失败，已切换到兼容画质")
        }
        PlaybackRecoveryAction.Fail -> {
            val request = ui.requestCompatibility
            if (!usingFallback && latestInfo?.qualities?.isNotEmpty() == true && request != null) request()
            else {
                toast("播放失败，请尝试切换清晰度")
                return true
            }
        }
    }
    return false
}
