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
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.application.AttachedPlayback
import com.aritxonly.bdfun.core.application.AttachedPlaybackState
import com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment
import com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner
import com.aritxonly.bdfun.core.application.PlaybackAttachment
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackDisposeOutcome
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.core.domain.resolveEffectiveVideoTrackEnabled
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
        liveActivity.pipHost.onTogglePlay = controller::togglePlaying
        liveActivity.pipHost.onAudioOnly = { controller.toggleAudioOnly(!controller.state.value.playback.audioOnly) }
        onDispose {
            liveActivity.pipHost.onTogglePlay = null
            liveActivity.pipHost.onAudioOnly = null
        }
    }
}

@Composable
internal fun LiveRoomBackgroundBridge(
    activity: ComponentActivity,
    context: Context,
    requestedRoomId: Long,
    controller: LiveRoomStateHolder,
    playback: LivePlaybackRuntime,
    liveController: PlaybackController,
    playing: Boolean,
    audioOnly: Boolean,
    roomOffline: Boolean,
) {
    val liveActivity = activity as? LiveRoomActivity
    val ownerToken = remember(liveActivity, activity) {
        liveActivity?.foregroundOwnerToken ?: ForegroundPlaybackOwner(activity)
    }
    val room = controller.displayRoom
    var currentAttachment by remember { mutableStateOf<PlaybackAttachment?>(null) }

    LaunchedEffect(room.roomId, room.title, room.uname, room.cover, room.face) {
        val roomId = room.roomId.takeIf { it > 0L } ?: requestedRoomId
        val title = room.title.ifBlank { "直播中" }
        val author = room.uname.ifBlank { "HyperBili 直播" }
        val cover = room.cover.ifBlank { room.face }
        playback.updateMediaMetadata(title, author, cover)
        AppGraph.backgroundPlayback.updateLiveInfo(roomId, title, author, cover)
    }
    LaunchedEffect(audioOnly, currentAttachment) {
        currentAttachment?.onAudioOnlyChanged(audioOnly)
    }
    LaunchedEffect(roomOffline, currentAttachment) {
        currentAttachment?.onUnavailableChanged(roomOffline)
    }
    LaunchedEffect(playing, currentAttachment) {
        if (playing) currentAttachment?.onPlaybackStarted()
    }
    DisposableEffect(controller, playback, liveActivity) {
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
        playback.setPlaybackCommandListener { nextPlaying -> controller.syncPlaying(nextPlaying) }
        playback.setMediaControlsEnabled(false)
        val attached = buildAttachedLivePlayback(
            context, requestedRoomId, controller, playback, liveController, ownerToken,
        )
        val lifecycle = liveActivity?.pageLifecycle
        val attachment = lifecycle?.attachPlayback(attached)
        currentAttachment = attachment
        onDispose {
            currentAttachment = null
            if (attachment != null) attachment.close()
            else attached.onDispose(PlaybackDisposeOutcome.Release)
        }
    }
}

private fun buildAttachedLivePlayback(
    context: Context,
    requestedRoomId: Long,
    controller: LiveRoomStateHolder,
    playback: LivePlaybackRuntime,
    liveController: PlaybackController,
    ownerToken: ForegroundPlaybackOwner,
): AttachedPlayback = object : AttachedPlayback {
    override val controller: PlaybackController get() = liveController

    override fun readState(): AttachedPlaybackState {
        val st = controller.state.value.playback
        return AttachedPlaybackState(
            playWhenReady = st.playing,
            ended = st.roomOffline,
            idle = false,
            unavailable = st.roomOffline,
            audioOnly = st.audioOnly,
            allowPip = !st.audioOnly && !st.roomOffline,
            eligibleToContinueOnExit = st.playing && !st.roomOffline,
        )
    }

    override fun pause() {
        if (controller.state.value.playback.playing) controller.togglePlaying()
    }

    override fun resume() {
        val st = controller.state.value.playback
        if (!st.playing && !st.roomOffline) controller.togglePlaying()
    }

    override fun applyAudioMode(userAudioOnly: Boolean, appInBackground: Boolean, inPip: Boolean) {
        playback.setVideoEnabled(resolveEffectiveVideoTrackEnabled(userAudioOnly, inBackground = appInBackground, inPip = inPip))
        liveController.setBackgroundAudioOnly(userAudioOnly || (appInBackground && !inPip))
    }

    override fun onDispose(outcome: PlaybackDisposeOutcome) {
        playback.setPlaybackCommandListener(null)
        AppGraph.backgroundPlayback.updateAudioOnlyMode(false)
        if (outcome == PlaybackDisposeOutcome.Adopt) {
            val currentRoom = controller.displayRoom
            val handOffRoomId = currentRoom.roomId.takeIf { it > 0L } ?: requestedRoomId
            controller.close(releasePlayback = false)
            playback.setVideoEnabled(false)
            BackgroundPlayback.adoptLive(
                exo = liveController,
                roomId = handOffRoomId,
                title = currentRoom.title.ifBlank { "直播中" },
                author = currentRoom.uname.ifBlank { "HyperBili 直播" },
                cover = currentRoom.cover.ifBlank { currentRoom.face },
                context = context,
                audioOnly = controller.state.value.playback.audioOnly,
            )
        } else {
            BackgroundPlayback.detach(ownerToken)
            controller.close(releasePlayback = true)
        }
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
    inPip: Boolean,
): Boolean {
    val ratio by playback.aspectRatio.collectAsState()
    val portrait = isPortraitStream(ratio, controller.displayRoom.portrait)
    LaunchedEffect(portrait, inPip) {
        if (!inPip) activity?.syncStreamOrientation(portrait)
    }
    return portrait
}
