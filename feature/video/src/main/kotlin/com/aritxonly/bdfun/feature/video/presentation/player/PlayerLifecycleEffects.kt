package com.aritxonly.bdfun.ui

import android.app.Activity
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.aritxonly.bdfun.core.domain.resolveEffectiveVideoTrackEnabled
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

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
    val latestAudioOnly by rememberUpdatedState(audioOnly)
    val latestSetVideoEnabled by rememberUpdatedState(setVideoEnabled)
    DisposableEffect(playback) {
        val pauseHook: (Boolean) -> Unit = { allowResume ->
            val tick = playback.refresh()
            val wasPlaying = playbackIntentIsPlaying(tick.ended, tick.playWhenReady) &&
                tick.phase != PlaybackPhase.Idle
            if (!allowResume) page.setPendingResume(null)
            else if (wasPlaying) page.setPendingResume { playback.play() }
            playback.pause()
        }
        page.registerPause(activity, pauseHook)
        onDispose {
            page.unregisterPause(pauseHook)
            page.setPendingResume(null)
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
): LifecycleEventObserver = LifecycleEventObserver { _, event ->
    when (event) {
        Lifecycle.Event.ON_PAUSE -> {
            val tick = playback.refresh()
            if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) {
                page.setPendingResume { playback.play() }
            }
        }
        Lifecycle.Event.ON_STOP -> {
            val leavingPage = activity?.isFinishing == true
            if (leavingPage && activity.intent?.getBooleanExtra("fromVideoPage", false) == true) {
                page.setPendingResume(null)
                playback.pause()
                return@LifecycleEventObserver
            }
            val tick = playback.refresh()
            if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) {
                page.setPendingResume { playback.play() }
            }
            val inPip = activity?.isInPictureInPictureMode == true
            val keepInBackground = !(leavingPage && continueAfterVideoExit())
            if (!backgroundPlay() && !inPip && keepInBackground) {
                playback.pause()
            } else if (backgroundPlay() && !inPip && keepInBackground) {
                setVideoEnabled(resolveEffectiveVideoTrackEnabled(audioOnly(), inBackground = true, inPip = false))
                playback.setBackgroundAudioOnly(true)
            }
        }
        Lifecycle.Event.ON_RESUME -> {
            val inPip = activity?.isInPictureInPictureMode == true
            playback.setBackgroundAudioOnly(false)
            setVideoEnabled(resolveEffectiveVideoTrackEnabled(audioOnly(), inBackground = false, inPip = inPip))
            page.resumeIfPending()
        }
        else -> Unit
    }
}
