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
import com.aritxonly.bdfun.feature.video.application.PlayerSourceCoordinator

@Composable
fun BindPlayerObserver(
    playback: PlaybackController,
    media: VideoMediaInput,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder,
    sourceCoordinator: PlayerSourceCoordinator,
    page: PlayerPageHost,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository,
    pageLifecycle: PlayerPageLifecycle,
    resumePlayback: () -> Boolean,
    adoptToBackground: (PlaybackController, HandedOffPlaybackState) -> Unit,
    diagnostics: PlayerDiagnostics,
) {
    val latestBvid by rememberUpdatedState(media.bvid)
    val latestQuality by rememberUpdatedState(media.quality)
    val latestResumePlayback by rememberUpdatedState(resumePlayback)
    val latestAdoptToBackground by rememberUpdatedState(adoptToBackground)
    val onPlayStateChanged = actions.transport.onPlayStateChanged
    var controlsVisible by ui.controlsVisible
    val slot = LocalPortraitSlot.current
    val portraitMode = LocalPortraitMode.current
    var currentAttachment by remember { mutableStateOf<PlaybackAttachment?>(null) }

    LaunchedEffect(currentAttachment) {
        val attachment = currentAttachment ?: return@LaunchedEffect
        snapshotFlow { ui.fsAudioOnly.value }.collect { attachment.onAudioOnlyChanged(it) }
    }

    DisposableEffect(playback, pageLifecycle, sourceCoordinator) {
        slot?.attach()
        lateinit var attachment: PlaybackAttachment
        val listener = createPlayerObserverListener(
            playback = playback,
            sourceCoordinator = sourceCoordinator,
            page = page,
            portraitMode = portraitMode,
            diagnostics = diagnostics,
            readBvid = { latestBvid },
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
                sourceCoordinator = sourceCoordinator,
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
    sourceCoordinator: PlayerSourceCoordinator,
    page: PlayerPageHost,
    portraitMode: PortraitMode?,
    diagnostics: PlayerDiagnostics,
    readBvid: () -> String,
    readQuality: () -> com.aritxonly.bdfun.core.model.video.Quality?,
    onPlayStateChanged: (Boolean) -> Unit,
    onPlaybackStarted: () -> Unit,
    onPlaybackEnded: () -> Unit,
): PlaybackController.Listener = object : PlaybackController.Listener {
    override fun onRenderedFirstFrame() {
        sourceCoordinator.onRenderedFirstFrame()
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
        sourceCoordinator.onPlaybackError(error)
    }
}

private fun buildAttachedVideoPlayback(
    playback: PlaybackController,
    ui: VideoPlayerUiStateHolder,
    sourceCoordinator: PlayerSourceCoordinator,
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
            sourceCoordinator = sourceCoordinator,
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
    sourceCoordinator: PlayerSourceCoordinator,
    resumePlayback: Boolean,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository,
    adoptToBackground: (PlaybackController, HandedOffPlaybackState) -> Unit,
    diagnostics: PlayerDiagnostics,
    slot: PortraitPlaybackSlot?,
) {
    val source = sourceCoordinator.handoffSnapshot()
    if (resumePlayback) {
        runCatching {
            val tick = playback.refresh()
            source.mediaKey?.split(":")?.let { key ->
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
                mediaKey = source.mediaKey,
                videoUrl = source.videoUrl,
                audioUrl = source.audioUrl,
                audioPreference = source.audioPreference,
                audioFallbackActive = playback.audioFallbackActive.value,
            ),
        )
    } else {
        diagnostics.log("VIDEO_EXIT", "onDispose->release bvid=$bvid release=${slot == null}")
        if (slot == null) playback.release()
    }
    slot?.detach(handOff)
}
