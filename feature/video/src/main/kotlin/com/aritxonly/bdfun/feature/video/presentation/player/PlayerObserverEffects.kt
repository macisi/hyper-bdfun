package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.aritxonly.bdfun.core.application.AttachedPlayback
import com.aritxonly.bdfun.core.application.AttachedPlaybackState
import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.PlaybackAttachment
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackDisposeOutcome
import com.aritxonly.bdfun.core.application.PlaybackFailure
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlayerPageLifecycle
import com.aritxonly.bdfun.core.application.canResumeAfterInterruption
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.PlaybackRecoveryAction
import com.aritxonly.bdfun.core.domain.selectPlaybackRecovery

@Composable
fun BindPlayerObserver(
    playback: PlaybackController,
    media: VideoMediaInput,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder,
    page: PlayerPageHost,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository,
    pageLifecycle: PlayerPageLifecycle,
    resumePlayback: () -> Boolean,
    adoptToBackground: (PlaybackController, HandedOffPlaybackState) -> Unit,
    diagnostics: PlayerDiagnostics,
) {
    val latestBvid by rememberUpdatedState(media.bvid)
    val latestInfo by rememberUpdatedState(media.info)
    val latestQuality by rememberUpdatedState(media.quality)
    val latestResumePlayback by rememberUpdatedState(resumePlayback)
    val latestAdoptToBackground by rememberUpdatedState(adoptToBackground)
    val onPlayStateChanged = actions.transport.onPlayStateChanged
    var controlsVisible by ui.controlsVisible
    val slot = LocalPortraitSlot.current
    val portraitMode = LocalPortraitMode.current
    var currentAttachment by remember { mutableStateOf<PlaybackAttachment?>(null) }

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

    LaunchedEffect(currentAttachment) {
        val attachment = currentAttachment ?: return@LaunchedEffect
        snapshotFlow { ui.fsAudioOnly.value }.collect { attachment.onAudioOnlyChanged(it) }
    }

    DisposableEffect(playback, pageLifecycle) {
        slot?.attach()
        lateinit var attachment: PlaybackAttachment
        val listener = createPlayerObserverListener(
            playback = playback,
            ui = ui,
            page = page,
            portraitMode = portraitMode,
            diagnostics = diagnostics,
            readBvid = { latestBvid },
            readInfo = { latestInfo },
            readQuality = { latestQuality },
            onPlayStateChanged = onPlayStateChanged,
            onPlaybackStarted = { attachment.onPlaybackStarted() },
            onPlaybackEnded = {
                attachment.onPlaybackEnded()
                controlsVisible = true
            },
        )
        playback.addListener(listener)
        attachment = pageLifecycle.attachPlayback(
            buildAttachedVideoPlayback(
                playback = playback,
                ui = ui,
                readBvid = { latestBvid },
                readResumePlayback = { latestResumePlayback() },
                progress = progress,
                adoptToBackground = { ctrl, state -> latestAdoptToBackground(ctrl, state) },
                diagnostics = diagnostics,
                slot = slot,
            ),
        )
        currentAttachment = attachment
        onDispose {
            currentAttachment = null
            playback.removeListener(listener)
            attachment.close()
        }
    }
}

private fun createPlayerObserverListener(
    playback: PlaybackController,
    ui: VideoPlayerUiStateHolder,
    page: PlayerPageHost,
    portraitMode: PortraitMode?,
    diagnostics: PlayerDiagnostics,
    readBvid: () -> String,
    readInfo: () -> com.aritxonly.bdfun.core.model.video.PlayInfo?,
    readQuality: () -> com.aritxonly.bdfun.core.model.video.Quality?,
    onPlayStateChanged: (Boolean) -> Unit,
    onPlaybackStarted: () -> Unit,
    onPlaybackEnded: () -> Unit,
): PlaybackController.Listener = object : PlaybackController.Listener {
    override fun onRenderedFirstFrame() {
        ui.renderedMediaKey.value = ui.preparedMediaKey.value
        diagnostics.log("PLAYER", "first-frame bvid=${readBvid()} q=${readQuality()?.id}")
    }

    override fun onPlayingChanged(playing: Boolean) {
        if (playing) onPlaybackStarted()
        onPlayStateChanged(playing)
        if (playing && portraitMode?.active == true) {
            portraitMode.consecutiveFailures = 0
            portraitMode.failedVideo = null
        }
    }

    override fun onPhaseChanged(phase: PlaybackPhase) {
        if (phase == PlaybackPhase.Buffering || phase == PlaybackPhase.Ready) {
            diagnostics.log(
                "PLAYER",
                "state=${if (phase == PlaybackPhase.Buffering) "buffering" else "ready"} " +
                    "bvid=${readBvid()} q=${readQuality()?.id}",
            )
        }
        if (phase == PlaybackPhase.Ready) playback.acknowledgeEnd()
        if (phase == PlaybackPhase.Ended) {
            onPlaybackEnded()
            page.controlsVisible = true
        }
    }

    override fun onError(error: PlaybackFailure) {
        val terminal = handlePlayerError(
            diagnostics.toast, error, readQuality(), readInfo(), ui, diagnostics.log,
        )
        if (terminal && portraitMode?.active == true) portraitMode.failedVideo = readBvid()
    }
}

private fun buildAttachedVideoPlayback(
    playback: PlaybackController,
    ui: VideoPlayerUiStateHolder,
    readBvid: () -> String,
    readResumePlayback: () -> Boolean,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository,
    adoptToBackground: (PlaybackController, HandedOffPlaybackState) -> Unit,
    diagnostics: PlayerDiagnostics,
    slot: PortraitPlaybackSlot?,
): AttachedPlayback = object : AttachedPlayback {
    override val controller: PlaybackController get() = playback

    override fun readState(): AttachedPlaybackState {
        val tick = playback.refresh()
        return AttachedPlaybackState(
            playWhenReady = tick.playWhenReady,
            ended = tick.ended,
            idle = tick.phase == PlaybackPhase.Idle,
            unavailable = false,
            audioOnly = ui.fsAudioOnly.value,
            allowPip = !ui.fsAudioOnly.value,
            eligibleToContinueOnExit = tick.phase != PlaybackPhase.Idle,
        )
    }

    override fun pause() {
        playback.pause()
    }

    override fun resume() {
        if (playback.refresh().canResumeAfterInterruption()) playback.play()
    }

    override fun applyAudioMode(userAudioOnly: Boolean, appInBackground: Boolean, inPip: Boolean) {
        playback.setAudioModeState(userAudioOnly, appInBackground, inPip)
    }

    override fun onDispose(outcome: PlaybackDisposeOutcome) {
        disposeObservedPlayback(
            outcome = outcome,
            playback = playback,
            bvid = readBvid(),
            ui = ui,
            resumePlayback = readResumePlayback(),
            progress = progress,
            adoptToBackground = adoptToBackground,
            diagnostics = diagnostics,
            slot = slot,
        )
    }
}

private fun disposeObservedPlayback(
    outcome: PlaybackDisposeOutcome,
    playback: PlaybackController,
    bvid: String,
    ui: VideoPlayerUiStateHolder,
    resumePlayback: Boolean,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository,
    adoptToBackground: (PlaybackController, HandedOffPlaybackState) -> Unit,
    diagnostics: PlayerDiagnostics,
    slot: PortraitPlaybackSlot?,
) {
    if (resumePlayback) {
        runCatching {
            val tick = playback.refresh()
            ui.preparedMediaKey.value?.split(":")?.let { key ->
                progress.save(key[0], key.getOrNull(1)?.toLongOrNull() ?: 0L, tick.positionMs, tick.durationMs)
            }
        }
    }
    val handOff = outcome == PlaybackDisposeOutcome.Adopt
    diagnostics.log(
        "VIDEO_EXIT",
        "onDispose bvid=$bvid outcome=$outcome phase=${playback.refresh().phase} hasSlot=${slot != null}",
    )
    if (handOff) {
        diagnostics.log("VIDEO_EXIT", "onDispose->adopt bvid=$bvid audioOnly=${ui.fsAudioOnly.value}")
        adoptToBackground(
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
