package com.aritxonly.bdfun.presentation.localvideo

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.domain.decidePlayerFrameRate
import com.aritxonly.bdfun.core.domain.formatLocalDurationMs
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.playback.LocalVideoPlayerController
import com.aritxonly.bdfun.ui.BindPlayerWindowHdrHeadroom
import com.aritxonly.bdfun.ui.PlayerWindowRefreshRateController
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
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    val isTablet = isTabletDevice(LocalConfiguration.current.smallestScreenWidthDp)
    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(LocalPlayerPanel.None) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var hud by remember { mutableStateOf<LocalGestureHud?>(null) }

    BackHandler {
        when {
            panel != LocalPlayerPanel.None -> panel = LocalPlayerPanel.None
            locked -> controlsVisible = true
            else -> onBack()
        }
    }
    BindLocalPlayerWindow(activity, state.playing && castingDeviceName == null)
    BindPlayerWindowHdrHeadroom(state.outputMode, fullscreen = true)
    BindLocalRefreshRate(activity, state.playing, panel != LocalPlayerPanel.None || controlsVisible, state.videoFrameRate, smartRefreshEnabled, isTablet)
    LocalPlayerTimers(controller, state.hasMedia, state.playing, scrubbing, controlsVisible, panel, interactionTick, pipMode, state.resumedFromMs) {
        controlsVisible = false
    }

    val panelActions = LocalPanelActions(
        onDismiss = { panel = LocalPlayerPanel.None },
        onOpenPanel = { panel = it },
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
    )

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = controller::createPlayerView,
            update = controller::syncPlayerView,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = if (state.mirrored) -1f else 1f },
        )
        if (castingDeviceName != null) {
            LocalVideoCastingOverlay(state.title, castingDeviceName, onBack, onOpenCast, onStopCast)
        } else if (!pipMode) {
            LocalVideoGestureLayer(
                locked = locked, playing = state.playing, positionMs = state.positionMs, durationMs = state.durationMs, speed = state.speed,
                onToggleControls = { controlsVisible = !controlsVisible; interactionTick++ },
                onTogglePlayPause = { controller.togglePlayPause(); interactionTick++ },
                onBoostChanged = controller::setBoost, onSeekCommit = { controller.seekTo(it); interactionTick++ }, onHudChange = { hud = it },
            )
            if (state.buffering && state.error == null && state.hasMedia) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center).size(36.dp), color = Color.White, strokeWidth = 2.5.dp)
            }
            if (!state.hasMedia || state.error != null) LocalEmptyOrErrorOverlay(state.error, onPickVideo, controller::retry)
            LocalGestureHudPill(hud)
            LocalResumePill(state.resumedFromMs, onRestart = controller::restartFromBeginning)
            LocalVideoControls(
                state = state, visible = controlsVisible, locked = locked, scrubbing = scrubbing, scrubPositionMs = scrubPositionMs,
                actions = LocalVideoControlActions(
                    onBack = onBack, onOpenCast = { interactionTick++; onOpenCast() }, onEnterPip = onEnterPip,
                    onOpenPanel = { panel = it; interactionTick++ }, onToggleLock = { locked = !locked; controlsVisible = true; interactionTick++ },
                    onTogglePlayPause = { controller.togglePlayPause(); interactionTick++ }, onToggleOrientation = { onToggleOrientation(); interactionTick++ },
                    onScrubChange = { active, pos -> scrubbing = active; scrubPositionMs = pos; interactionTick++ },
                    onSeekCommit = { controller.seekTo(it); interactionTick++ },
                ),
            )
            LocalVideoOptionsSheet(panel, state, panelActions)
        }
    }
}

@Composable
private fun LocalPlayerTimers(
    controller: LocalVideoPlayerController,
    hasMedia: Boolean,
    playing: Boolean,
    scrubbing: Boolean,
    controlsVisible: Boolean,
    panel: LocalPlayerPanel,
    interactionTick: Int,
    pipMode: Boolean,
    resumedFromMs: Long?,
    onHideControls: () -> Unit,
) {
    LaunchedEffect(playing, scrubbing, hasMedia) {
        var ticks = 0
        while (hasMedia && !scrubbing) {
            controller.refreshPosition()
            if (playing && ++ticks % 20 == 0) controller.persistProgress()
            delay(if (playing) 250L else 600L)
        }
    }
    LaunchedEffect(controlsVisible, playing, scrubbing, panel, interactionTick, pipMode) {
        if (!pipMode && controlsVisible && playing && !scrubbing && panel == LocalPlayerPanel.None) {
            delay(3_500L)
            onHideControls()
        }
    }
    LaunchedEffect(resumedFromMs) {
        if (resumedFromMs != null) { delay(5_000L); controller.dismissResumeBanner() }
    }
}

@Composable
private fun BindLocalRefreshRate(
    activity: Activity?,
    playing: Boolean,
    interacting: Boolean,
    videoFps: Float,
    enabled: Boolean,
    isTablet: Boolean,
) {
    val window = activity?.window ?: return
    val controller = remember(window) { PlayerWindowRefreshRateController(window) }
    DisposableEffect(controller) { controller.attach(); onDispose { controller.restore() } }
    LaunchedEffect(controller, playing, interacting, videoFps, enabled, isTablet) {
        if (!enabled || isTablet) { controller.restore(); return@LaunchedEffect }
        val decision = decidePlayerFrameRate(playing, interacting, fullscreen = true, videoFrameRate = videoFps, enabled = true, allowLtpoVrr = true)
        controller.setPowerSavingsBalanced(true)
        controller.apply(decision.windowHz)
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
            Text("从头播放", color = Color(0xFFFB7299), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun BindLocalPlayerWindow(activity: Activity?, playing: Boolean) {
    DisposableEffect(activity) {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            activity?.window?.let { window ->
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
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
                if (error != null) OverlayActionButton("重试", primary = false, onClick = onRetry)
                OverlayActionButton("选择本地视频", primary = true, onClick = onPickVideo)
            }
        }
    }
}

@Composable
private fun OverlayActionButton(label: String, primary: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(Capsule()).background(if (primary) Color(0xFFFB7299) else Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 9.dp),
    ) { Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}
