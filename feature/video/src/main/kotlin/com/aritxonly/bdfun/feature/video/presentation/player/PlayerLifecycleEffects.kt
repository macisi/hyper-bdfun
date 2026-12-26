package com.aritxonly.bdfun.ui

import android.app.Activity
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.aritxonly.bdfun.core.domain.resolveEffectiveVideoTrackEnabled
import com.aritxonly.bdfun.core.domain.resolveStopLifecycleDecision
import com.aritxonly.bdfun.core.domain.shouldExecutePendingResume
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

val LocalVideoExitLogger = staticCompositionLocalOf<((String, String) -> Unit)?> { null }

@Composable
fun BindPlayerLifecycle(
    playback: PlaybackController,
    page: PlayerPageHost,
    backgroundPlay: () -> Boolean,
    continueAfterVideoExit: () -> Boolean,
    audioOnly: () -> Boolean = { page.audioOnly },
    setVideoEnabled: (Boolean) -> Unit = { (playback as? VideoPlaybackPlatform)?.setVideoEnabled(it) },
) {
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val activity = (lifecycleOwner as? Activity) ?: (LocalContext.current as? Activity)
    val exitLog = LocalVideoExitLogger.current
    val latestAudioOnly by rememberUpdatedState(audioOnly)
    val latestSetVideoEnabled by rememberUpdatedState(setVideoEnabled)
    DisposableEffect(playback) {
        val pauseHook: (Boolean) -> Unit = { allowResume ->
            val tick = playback.refresh()
            val wasPlaying = playbackIntentIsPlaying(tick.ended, tick.playWhenReady) &&
                tick.phase != PlaybackPhase.Idle
            if (!allowResume) page.setPendingResume(null)
            else if (wasPlaying) page.setPendingResume {
                if (shouldExecutePendingResume(playback.refresh().ended)) playback.play()
            }
            playback.pause()
        }
        page.registerPause(activity, pauseHook)
        onDispose {
            page.unregisterPause(pauseHook)
            page.setPendingResume(null)
        }
    }
    LaunchedEffect(lifecycleOwner, playback) {
        snapshotFlow { latestAudioOnly() }.collect { userAudioOnly ->
            val inBackground = !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            val inPip = activity?.isInPictureInPictureMode == true
            playback.setAudioModeState(userAudioOnly, inBackground, inPip)
        }
    }
    DisposableEffect(lifecycleOwner, playback) {
        val observer = createPlayerLifecycleObserver(
            playback,
            page,
            activity,
            backgroundPlay,
            continueAfterVideoExit,
            { latestAudioOnly() },
            { latestSetVideoEnabled(it) },
            exitLog,
        )
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

private fun createPlayerLifecycleObserver(
    playback: PlaybackController,
    page: PlayerPageHost,
    activity: Activity?,
    backgroundPlay: () -> Boolean,
    continueAfterVideoExit: () -> Boolean,
    audioOnly: () -> Boolean,
    setVideoEnabled: (Boolean) -> Unit,
    exitLog: ((String, String) -> Unit)? = null,
): LifecycleEventObserver = LifecycleEventObserver { _, event ->
    when (event) {
        Lifecycle.Event.ON_STOP -> {
            val tick = playback.refresh()
            val inPip = activity?.isInPictureInPictureMode == true
            val leavingPage = activity?.isFinishing == true
            val fromVideoPage = activity?.intent?.getBooleanExtra("fromVideoPage", false) == true
            val bgPlay = backgroundPlay()
            val continueOnExit = continueAfterVideoExit()
            val decision = resolveStopLifecycleDecision(
                backgroundPlay = bgPlay,
                inPip = inPip,
                leavingPage = leavingPage,
                fromVideoPage = fromVideoPage,
                continueAfterVideoExit = continueOnExit,
                ended = tick.ended,
                playWhenReady = tick.playWhenReady,
            )
            exitLog?.invoke(
                "VIDEO_EXIT",
                "ON_STOP leavingPage=$leavingPage inPip=$inPip fromVideoPage=$fromVideoPage " +
                    "bgPlay=$bgPlay continueOnExit=$continueOnExit ended=${tick.ended} " +
                    "playWhenReady=${tick.playWhenReady} pause=${decision.pausePlayback} " +
                    "bgAudioOnly=${decision.enterBackgroundAudioOnly} " +
                    "clearPending=${decision.clearPendingResume} recPending=${decision.recordPendingResume}",
            )
            if (decision.clearPendingResume) page.setPendingResume(null)
            else if (decision.recordPendingResume) page.setPendingResume {
                if (shouldExecutePendingResume(playback.refresh().ended)) playback.play()
            }
            if (decision.pausePlayback) playback.pause()
            if (decision.enterBackgroundAudioOnly) {
                playback.setAudioModeState(userAudioOnly = audioOnly(), appInBackground = true, inPip = false)
                setVideoEnabled(resolveEffectiveVideoTrackEnabled(audioOnly(), inBackground = true, inPip = false))
            }
        }
        Lifecycle.Event.ON_RESUME -> {
            val inPip = activity?.isInPictureInPictureMode == true
            val userAudioOnly = audioOnly()
            playback.setAudioModeState(userAudioOnly = userAudioOnly, appInBackground = false, inPip = inPip)
            setVideoEnabled(resolveEffectiveVideoTrackEnabled(userAudioOnly, inBackground = false, inPip = inPip))
            page.resumeIfPending()
        }
        else -> Unit
    }
}
