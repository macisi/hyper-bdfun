package com.aritxonly.bdfun

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment
import com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.domain.LivePlayback
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.core.domain.resolveEffectiveVideoTrackEnabled
import com.aritxonly.bdfun.core.domain.resolveStopLifecycleDecision
import com.aritxonly.bdfun.core.domain.shouldHandOffOnPlayerPageDispose
import com.aritxonly.bdfun.feature.live.application.LiveRoomStateHolder
import com.aritxonly.bdfun.feature.live.presentation.LivePlaybackRuntime
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.playback.buildLivePipParams
import com.aritxonly.bdfun.ui.BackgroundPlayback

@Composable
internal fun LiveRoomPipEffects(
    activity: ComponentActivity,
    context: Context,
    settings: SettingsBindings,
    controller: LiveRoomStateHolder,
    playing: Boolean,
    audioOnly: Boolean,
    roomOffline: Boolean,
    playerBounds: Rect?,
) {
    val liveActivity = activity as? LiveRoomActivity ?: return
    val autoEnter = settings.backgroundPlay && settings.backgroundPip && !audioOnly && !roomOffline && playing
    LaunchedEffect(playing, autoEnter, playerBounds) {
        val params = buildLivePipParams(context, playing, autoEnter, playerBounds)
        liveActivity.latestPipParams = params
        runCatching { liveActivity.setPictureInPictureParams(params) }
    }
    DisposableEffect(liveActivity, controller) {
        liveActivity.onPipTogglePlay = controller::togglePlaying
        liveActivity.onPipAudioOnly = { controller.toggleAudioOnly(!controller.state.value.playback.audioOnly) }
        liveActivity.onPipStopAndClose = {
            if (controller.state.value.playback.playing) controller.togglePlaying()
            controller.close(releasePlayback = true)
        }
        onDispose {
            liveActivity.onPipTogglePlay = null
            liveActivity.onPipAudioOnly = null
            liveActivity.onPipStopAndClose = null
        }
    }
}

@Composable
internal fun LiveRoomBackgroundBridge(
    activity: ComponentActivity,
    context: Context,
    requestedRoomId: Long,
    settings: SettingsBindings,
    controller: LiveRoomStateHolder,
    playback: LivePlaybackRuntime,
    liveController: PlaybackController,
    audioOnly: Boolean,
    roomOffline: Boolean,
) {
    val ownerToken = remember(activity) { ForegroundPlaybackOwner(activity) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val room = controller.displayRoom
    LaunchedEffect(room.roomId, room.title, room.uname, room.cover, room.face) {
        val roomId = room.roomId.takeIf { it > 0L } ?: requestedRoomId
        val title = room.title.ifBlank { "直播中" }
        val author = room.uname.ifBlank { "HyperBili 直播" }
        val cover = room.cover.ifBlank { room.face }
        playback.updateMediaMetadata(title, author, cover)
        AppGraph.backgroundPlayback.updateLiveInfo(roomId, title, author, cover)
    }
    LaunchedEffect(audioOnly) {
        (activity as? LiveRoomActivity)?.liveAudioOnlyActive = audioOnly
        AppGraph.backgroundPlayback.updateAudioOnlyMode(audioOnly)
        liveController.setBackgroundAudioOnly(audioOnly)
    }
    LaunchedEffect(roomOffline) {
        (activity as? LiveRoomActivity)?.liveRoomOffline = roomOffline
        if (!roomOffline) return@LaunchedEffect
        (activity as? LiveRoomActivity)?.liveAudioOnlyActive = false
        AppGraph.backgroundPlayback.updateAudioOnlyMode(false)
        liveController.setBackgroundAudioOnly(false)
        AppGraph.backgroundPlayback.stopKeepAlive()
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            AppGraph.backgroundPlayback.stopDetached()
            AppGraph.backgroundPlayback.detach(ownerToken)
        }
    }
    DisposableEffect(controller, playback) {
        val liveActivity = activity as? LiveRoomActivity
        liveActivity?.isLivePlaying = { controller.state.value.playback.playing }
        liveActivity?.onPauseForExit = {
            if (controller.state.value.playback.playing) controller.togglePlaying()
        }
        val attachmentActions = object : ForegroundPlaybackAttachment.Actions {
            override fun next() {}
            override fun previous() {}
            override fun togglePlayPause() = controller.togglePlaying()
            override fun boostStart() {}
            override fun boostEnd() {}
            override fun seekTo(ms: Long) {}
            override fun exit() {
                if (controller.state.value.playback.playing) controller.togglePlaying()
                activity.finish()
            }
        }
        AppGraph.backgroundPlayback.attach(ownerToken, liveController, attachmentActions)
        playback.setPlaybackCommandListener { playing -> controller.syncPlaying(playing) }
        playback.setMediaControlsEnabled(false)
        onDispose {
            disposeLiveBackgroundBridge(
                activity, context, requestedRoomId, settings, controller, playback, liveController, ownerToken,
            )
        }
    }
}

private fun disposeLiveBackgroundBridge(
    activity: ComponentActivity,
    context: Context,
    requestedRoomId: Long,
    settings: SettingsBindings,
    controller: LiveRoomStateHolder,
    playback: LivePlaybackRuntime,
    liveController: PlaybackController,
    ownerToken: ForegroundPlaybackOwner,
) {
    val liveActivity = activity as? LiveRoomActivity
    liveActivity?.onPauseForExit = null
    liveActivity?.isLivePlaying = { false }
    playback.setPlaybackCommandListener(null)
    liveActivity?.liveAudioOnlyActive = false
    AppGraph.backgroundPlayback.updateAudioOnlyMode(false)
    val snapshot = controller.state.value.playback
    val returningToLive = activity.intent?.getBooleanExtra(LiveRoomActivity.EXTRA_FROM_LIVE_PAGE, false) == true
    val shouldHandOff = !returningToLive &&
        shouldHandOffOnPlayerPageDispose(
            finishing = activity.isFinishing,
            changingConfiguration = activity.isChangingConfigurations,
            continueAfterVideoExit = settings.continueAfterVideoExit,
            handOffRequested = BackgroundPlayback.shouldHandOff(),
            playing = snapshot.playing,
            unavailable = snapshot.roomOffline,
        )
    if (shouldHandOff) {
        val currentRoom = controller.displayRoom
        val handOffRoomId = currentRoom.roomId.takeIf { it > 0L } ?: requestedRoomId
        BackgroundPlayback.cancelHandOff()
        controller.close(releasePlayback = false)
        playback.setVideoEnabled(false)
        BackgroundPlayback.adoptLive(
            exo = liveController,
            roomId = handOffRoomId,
            title = currentRoom.title.ifBlank { "直播中" },
            author = currentRoom.uname.ifBlank { "HyperBili 直播" },
            cover = currentRoom.cover.ifBlank { currentRoom.face },
            context = context,
            audioOnly = snapshot.audioOnly,
        )
    } else {
        BackgroundPlayback.cancelHandOff()
        BackgroundPlayback.detach(ownerToken)
        controller.close(releasePlayback = true)
    }
}

@Composable
internal fun LiveRoomLifecycleEffects(
    activity: ComponentActivity,
    controller: LiveRoomStateHolder,
    playback: LivePlayback,
    liveController: PlaybackController,
    audioOnlyProvider: () -> Boolean,
    backgroundPlayProvider: () -> Boolean,
) {
    val owner = LocalLifecycleOwner.current
    val pendingResume = remember { mutableStateOf(false) }
    DisposableEffect(owner, activity, controller, playback, liveController) {
        val observer = LifecycleEventObserver { _, event ->
            val audioOnly = audioOnlyProvider()
            val inPip = activity.isInPictureInPictureMode
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val decision = resolveStopLifecycleDecision(
                        backgroundPlay = backgroundPlayProvider(),
                        inPip = inPip,
                        leavingPage = activity.isFinishing && !activity.isChangingConfigurations,
                        fromVideoPage = activity.intent?.getBooleanExtra(LiveRoomActivity.EXTRA_FROM_LIVE_PAGE, false) == true,
                        continueAfterVideoExit = AppGraph.settings.continueAfterVideoExit,
                        ended = controller.state.value.playback.roomOffline,
                        playWhenReady = controller.state.value.playback.playing,
                    )
                    if (decision.clearPendingResume) pendingResume.value = false
                    if (decision.pausePlayback) {
                        if (decision.recordPendingResume) pendingResume.value = true
                        if (controller.state.value.playback.playing) controller.togglePlaying()
                    } else if (decision.enterBackgroundAudioOnly) {
                        playback.setVideoEnabled(resolveEffectiveVideoTrackEnabled(audioOnly, inBackground = true, inPip = inPip))
                        if (!inPip) liveController.setBackgroundAudioOnly(true)
                    } else if (inPip) {
                        playback.setVideoEnabled(resolveEffectiveVideoTrackEnabled(audioOnly, inBackground = true, inPip = true))
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    liveController.setBackgroundAudioOnly(audioOnly)
                    playback.setVideoEnabled(resolveEffectiveVideoTrackEnabled(audioOnly, inBackground = false, inPip = inPip))
                    if (pendingResume.value) {
                        pendingResume.value = false
                        if (!controller.state.value.playback.playing && !controller.state.value.playback.roomOffline) {
                            controller.togglePlaying()
                        }
                    }
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

@Composable
internal fun LiveRoomWindowEffects(activity: ComponentActivity, playing: Boolean) {
    DisposableEffect(playing) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (playing) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
        onDispose { activity.window.clearFlags(flag) }
    }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isTablet = isTabletDevice(config.smallestScreenWidthDp)
    BackHandler(enabled = isLandscape && !isTablet) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}

@Composable
internal fun LivePortraitOrientationEffect(
    playback: LivePlaybackRuntime,
    controller: LiveRoomStateHolder,
    activity: LiveRoomActivity?,
): Boolean {
    val ratio by playback.aspectRatio.collectAsState()
    val portrait = isPortraitStream(ratio, controller.displayRoom.portrait)
    LaunchedEffect(portrait, activity?.pipMode) {
        if (activity?.pipMode != true) activity?.syncStreamOrientation(portrait)
    }
    return portrait
}
