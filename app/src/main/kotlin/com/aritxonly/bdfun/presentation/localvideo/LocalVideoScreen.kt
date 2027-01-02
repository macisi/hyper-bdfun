package com.aritxonly.bdfun.presentation.localvideo

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.application.PlaybackDisplaySpec
import com.aritxonly.bdfun.core.domain.formatLocalDurationMs
import com.aritxonly.bdfun.feature.localvideo.application.LocalPlayerPanel
import com.aritxonly.bdfun.feature.localvideo.application.LocalVideoUiState
import com.aritxonly.bdfun.feature.localvideo.application.LocalVideoUiStateHolder
import com.aritxonly.bdfun.playback.LocalVideoPlayerController
import com.aritxonly.bdfun.ui.BindPlaybackWindowDisplay
import com.aritxonly.bdfun.ui.FingerBackHandler
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay

@Composable
internal fun LocalVideoScreen(
    controller: LocalVideoPlayerController,
    pipMode: Boolean,
    castingDeviceName: String?,
    smartRefreshEnabled: Boolean,
    onBack: () -> Unit,
    onPickVideo: () -> Unit,
    onPickSubtitle: () -> Unit,
    onToggleOrientation: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenCast: () -> Unit,
    onStopCast: () -> Unit,
    pipSubtitles: LocalPipSubtitlesConfig = LocalPipSubtitlesConfig(),
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val uiHolder = remember { LocalVideoUiStateHolder() }
    val ui by uiHolder.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current

    BindLocalVideoBackHandlers(activity, uiHolder, ui, onBack)
    BindLocalPlayerWindow(activity, state.playing && castingDeviceName == null)
    BindPlaybackWindowDisplay(
        spec = PlaybackDisplaySpec(
            enabled = smartRefreshEnabled, fullscreen = !pipMode, playing = state.playing,
            controlsOpen = ui.controlsVisible || ui.scrubbing || ui.panel != LocalPlayerPanel.None,
            audioOnly = false, videoFps = state.videoFrameRate, highRefreshDanmaku = false, outputMode = state.outputMode,
        ),
        interactionTick = ui.interactionTick, surfacePort = controller.surfaceFrameRatePort,
    )
    LocalPlayerTimers(controller, ui, state.hasMedia, state.playing, pipMode, state.resumedFromMs, uiHolder::hideControls)

    val panelActions = LocalPanelActions(
        onDismiss = uiHolder::closePanel,
        onOpenPanel = uiHolder::openPanel,
        onPickVideo = onPickVideo,
        onEnterPip = onEnterPip,
        onOpenCast = onOpenCast,
        onToggleMirror = controller::toggleMirror,
        onCycleResize = controller::cycleResizeMode,
        onToggleLoop = controller::toggleLoop,
        onSelectSpeed = controller::setSpeed,
        tracks = LocalTrackActions(
            onSelectAudio = { controller.selectAudioTrack(it.groupIndex, it.trackIndex) },
            onSelectSubtitle = { controller.selectSubtitleTrack(it.groupIndex, it.trackIndex) },
            onDisableSubtitles = controller::disableSubtitles,
            onPickSubtitle = onPickSubtitle,
        ),
        pipSubtitles = pipSubtitles,
    )
    val hideSubtitlesForPip = !com.aritxonly.bdfun.core.domain.shouldShowSubtitlesInPlayer(pipMode, pipSubtitles.enabled)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = controller::createPlayerView,
            update = { controller.syncPlayerView(it, hideSubtitles = hideSubtitlesForPip) },
            modifier = Modifier.fillMaxSize().then(if (state.mirrored) Modifier.graphicsLayer { scaleX = -1f } else Modifier),
        )
        if (castingDeviceName != null) {
            LocalVideoCastingOverlay(state.title, castingDeviceName, onBack, onOpenCast, onStopCast)
        } else if (!pipMode) {
            LocalVideoGestureLayer(
                locked = ui.locked, playing = state.playing, positionMs = state.positionMs, durationMs = state.durationMs, speed = state.speed,
                onToggleControls = uiHolder::toggleControls,
                onTogglePlayPause = { controller.togglePlayPause(); uiHolder.bumpInteraction() },
                onBoostChanged = controller::setBoost,
                onSeekCommit = { controller.seekTo(it); uiHolder.bumpInteraction() },
                onHudChange = uiHolder::setHud,
            )
            if (state.buffering && state.error == null && state.hasMedia) {
                InfiniteProgressIndicator(modifier = Modifier.align(Alignment.Center), color = Color.White, size = 32.dp, strokeWidth = 2.5.dp)
            }
            if (!state.hasMedia || state.error != null) LocalEmptyOrErrorOverlay(state.error, onPickVideo, controller::retry)
            LocalGestureHudPill(ui.hud)
            LocalResumePill(state.resumedFromMs, onRestart = controller::restartFromBeginning)
            LocalVideoControls(
                state = state, visible = ui.controlsVisible, locked = ui.locked, scrubbing = ui.scrubbing, scrubPositionMs = ui.scrubPositionMs,
                actions = LocalVideoControlActions(
                    onBack = onBack, onOpenCast = { uiHolder.bumpInteraction(); onOpenCast() }, onEnterPip = onEnterPip,
                    onOpenPanel = uiHolder::openPanel, onToggleLock = uiHolder::toggleLock,
                    onTogglePlayPause = { controller.togglePlayPause(); uiHolder.bumpInteraction() },
                    onToggleOrientation = { onToggleOrientation(); uiHolder.bumpInteraction() },
                    onScrubChange = uiHolder::setScrubbing, onSeekCommit = { controller.seekTo(it); uiHolder.bumpInteraction() },
                ),
            )
            LocalVideoOptionsSheet(ui.panel, state, panelActions)
        }
    }
}

@Composable
private fun BindLocalVideoBackHandlers(
    activity: Activity?,
    uiHolder: LocalVideoUiStateHolder,
    ui: LocalVideoUiState,
    onBack: () -> Unit,
) {
    val handlesInternally = ui.panel != LocalPlayerPanel.None || ui.locked
    val slide = (activity as? com.aritxonly.bdfun.BdFunActivity)?.activitySlide
    FingerBackHandler(
        enabled = !handlesInternally && slide != null,
        onPreview = { slide?.preview(it) },
        onCancel = { slide?.cancelPreview() },
        onCommit = onBack,
    )
    BackHandler(enabled = handlesInternally) {
        uiHolder.handleBack()
    }
}

@Composable
private fun LocalPlayerTimers(
    controller: LocalVideoPlayerController,
    ui: LocalVideoUiState,
    hasMedia: Boolean,
    playing: Boolean,
    pipMode: Boolean,
    resumedFromMs: Long?,
    onHideControls: () -> Unit,
) {
    LaunchedEffect(playing, ui.scrubbing, hasMedia) {
        var ticks = 0
        while (hasMedia && !ui.scrubbing) {
            controller.refreshPosition()
            if (playing && ++ticks % 20 == 0) controller.persistProgress()
            delay(if (playing) 250L else 600L)
        }
    }
    LaunchedEffect(ui.controlsVisible, playing, ui.scrubbing, ui.panel, ui.interactionTick, pipMode) {
        if (!pipMode && ui.controlsVisible && playing && !ui.scrubbing && ui.panel == LocalPlayerPanel.None) {
            delay(3_500L)
            onHideControls()
        }
    }
    LaunchedEffect(resumedFromMs) {
        if (resumedFromMs != null) { delay(5_000L); controller.dismissResumeBanner() }
    }
}

@Composable
private fun BoxScope.LocalResumePill(resumedFromMs: Long?, onRestart: () -> Unit) {
    AnimatedVisibility(
        visible = resumedFromMs != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding().displayCutoutPadding().padding(start = 18.dp, bottom = 84.dp),
    ) {
        val ms = resumedFromMs ?: return@AnimatedVisibility
        Row(
            modifier = Modifier.clip(Capsule()).background(Color.Black.copy(alpha = 0.68f)).clickable(onClick = onRestart).padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("已从 ${formatLocalDurationMs(ms)} 续播", color = Color.White, fontSize = 12.sp)
            val restartAccent = localOverlayAccent()
            Text("从头播放", color = restartAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun BindLocalPlayerWindow(activity: Activity?, playing: Boolean) {
    DisposableEffect(activity) {
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    LaunchedEffect(activity, playing) {
        val window = activity?.window ?: return@LaunchedEffect
        if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun LocalEmptyOrErrorOverlay(error: String?, onPickVideo: () -> Unit, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(error ?: "请选择本地视频文件开始播放", color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (error != null) LocalActionPill("重试", primary = false, onClick = onRetry)
                LocalActionPill("选择本地视频", primary = true, onClick = onPickVideo)
            }
        }
    }
}
