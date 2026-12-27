package com.aritxonly.bdfun

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.domain.LivePlayback
import com.aritxonly.bdfun.core.domain.resolveEffectiveVideoTrackEnabled
import com.aritxonly.bdfun.feature.live.application.LiveRoomStateHolder
import com.aritxonly.bdfun.feature.live.presentation.LivePlaybackRuntime
import com.aritxonly.bdfun.playback.buildLivePipParams
import com.aritxonly.bdfun.playback.tryEnterLivePip
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.LiveRoomScreen
import com.aritxonly.bdfun.ui.LiveRoomContent
import com.aritxonly.bdfun.ui.LiveRoomActions
import com.aritxonly.bdfun.ui.LiveRoomLocalState
import com.aritxonly.bdfun.ui.LiveRoomPanelActions
import com.aritxonly.bdfun.ui.LiveRoomLocalActions
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.bdfun.ui.BdFunTheme
import kotlinx.coroutines.launch

@Composable
internal fun LiveRoomTheme(settings: SettingsBindings, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSettingsBindings provides settings,
        com.aritxonly.bdfun.ui.LocalRichTextDependencies provides AppGraph.richTextDependencies,
    ) {
        com.aritxonly.bdfun.ui.BindHapticIntensity(settings)
        BdFunTheme(
            dark = true,
            lightColors = hyperLightColors(),
            darkColors = hyperDarkColors(),
            materialColors = appMaterialColors(dark = true),
            blurEnabled = settings.blurEnabled, refractionEnabled = settings.refractionEnabled, fontScale = settings.fontScale,
            hapticsEnabled = settings.vibrationEnabled,
            predictiveBackEnabled = settings.predictiveBackEnabled,
        ) { com.aritxonly.bdfun.ui.WithOfficialMiuixGlass { content() } }
    }
}

@Composable
internal fun LiveRoomRoute(activity: ComponentActivity, requestedRoomId: Long, initialAudioOnly: Boolean = false) {
    val context = LocalContext.current
    val settings = LocalSettingsBindings.current
    val scope = rememberCoroutineScope()
    val playback = remember { AppGraph.createLivePlayback(context) }
    val liveController = remember(playback) { playback.asPlaybackController() }
    val connection = remember { AppGraph.liveDanmakuConnection(scope) }
    val controller = remember { AppGraph.liveRoomState(requestedRoomId, scope, connection, playback) }
    val state by controller.state.collectAsStateWithLifecycle()
    val liveActivity = activity as? LiveRoomActivity
    val portrait = LivePortraitOrientationEffect(playback, controller, liveActivity)
    var liked by remember(controller) { mutableStateOf(false) }
    var confirmed by remember(controller) { mutableStateOf(false) }
    var pendingLikes by remember(controller) { mutableIntStateOf(0) }
    var likeJob by remember(controller) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var playerBounds by remember { mutableStateOf<android.graphics.Rect?>(null) }
    LiveRoomBackgroundBridge(
        activity = activity, context = context, requestedRoomId = requestedRoomId,
        settings = settings, controller = controller, playback = playback,
        liveController = liveController, audioOnly = state.playback.audioOnly,
        roomOffline = state.playback.roomOffline,
    )
    LiveRoomPipEffects(
        activity = activity, context = context, settings = settings, controller = controller,
        playing = state.playback.playing, audioOnly = state.playback.audioOnly,
        roomOffline = state.playback.roomOffline, playerBounds = playerBounds,
    )
    LaunchedEffect(requestedRoomId) { controller.loadRoom(initialAudioOnly) }
    LaunchedEffect(state.content.roomId) {
        launch { controller.loadEmotes() }
        launch { controller.loadSuperChats(state.content.roomId) }
        controller.loadInteraction()
    }
    LaunchedEffect(state.content.roomId, state.playback.reloadTick) { controller.receiveDanmaku() }
    LaunchedEffect(state.playback.url, playback) { state.playback.url?.let(controller::startPlaybackIfNotPrepared) }
    LiveRoomWindowEffects(activity, state.playback.playing)
    LiveRoomLifecycleEffects(
        activity = activity, controller = controller, playback = playback, liveController = liveController,
        audioOnlyProvider = { controller.state.value.playback.audioOnly },
        backgroundPlayProvider = { settings.backgroundPlay },
    )
    val actions = buildLiveRoomActions(
        activity = activity, liveActivity = liveActivity, context = context, scope = scope,
        controller = controller, playerBoundsProvider = { playerBounds },
        onPlayerBoundsChanged = { playerBounds = it },
        onLikeTriggered = {
            liked = true
            pendingLikes++
            // 连续点击累加，但定时任务只保留一个；不能每点一次就 cancel 重来，否则连击时永远不上报。
            if (likeJob?.isActive != true) likeJob = scope.launch {
                while (pendingLikes > 0) {
                    kotlinx.coroutines.delay(800)
                    val count = pendingLikes
                    pendingLikes = 0
                    val result = controller.likeRoom(count) { confirmed = true }
                    liked = confirmed || pendingLikes > 0
                    result?.let(context::showToast) // 成功静默，只有登录失效、房间未就绪或网络失败时才提示。
                }
            }
        },
    )
    LiveRoomScreen(
        portraitStream = portrait,
        content = LiveRoomContent(
            controller.displayRoom, state.messages, state.playback.error,
            state.content.qualities, state.playback.quality, state.content.emotes,
            state.playback.playing, state.playback.danmakuEnabled,
            audience = state.audience,
            liked = liked,
            local = LiveRoomLocalState(
                audioOnly = state.playback.audioOnly,
                audioOnlyFallbackActive = state.playback.audioOnlyFallbackActive,
                roomOffline = state.playback.roomOffline,
                inPipMode = liveActivity?.pipMode == true,
            ),
        ),
        actions = actions,
        player = if (state.playback.url != null) playback else null,
    )
}

private fun buildLiveRoomActions(
    activity: ComponentActivity,
    liveActivity: LiveRoomActivity?,
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
    controller: LiveRoomStateHolder,
    playerBoundsProvider: () -> android.graphics.Rect?,
    onPlayerBoundsChanged: (android.graphics.Rect) -> Unit,
    onLikeTriggered: () -> Unit,
): LiveRoomActions = LiveRoomActions(
    onSend = { text -> scope.launch { controller.sendMessage(text)?.let(context::showToast) } },
    onLike = onLikeTriggered,
    onBack = { activity.finish() },
    onSelectQuality = { qn -> if (qn != controller.state.value.playback.quality) controller.reload(qn) },
    onTogglePlay = controller::togglePlaying,
    onToggleDanmaku = controller::toggleDanmaku,
    onToggleFullscreen = { toggleLiveFullscreen(activity) },
    onReload = { controller.reload(controller.state.value.playback.quality) },
    onFollow = { scope.launch { controller.toggleFollow()?.let(context::showToast) } },
    panels = LiveRoomPanelActions(
        viewers = controller::audience,
        gifts = controller::gifts,
        more = controller::recommendations,
    ),
    local = LiveRoomLocalActions(
        onToggleAudioOnly = controller::toggleAudioOnly,
        onEnterPip = {
            if (controller.state.value.playback.roomOffline) {
                context.showToast("主播当前未开播")
            } else {
                val params = buildLivePipParams(
                    context = context,
                    playing = controller.state.value.playback.playing,
                    autoEnter = false,
                    sourceRect = playerBoundsProvider(),
                )
                if (liveActivity?.tryEnterLivePip(params) != true) {
                    context.showToast("当前设备暂不支持画中画")
                }
            }
        },
        onPlayerBoundsChanged = onPlayerBoundsChanged,
    ),
)

@Composable
private fun LiveRoomPipEffects(
    activity: ComponentActivity,
    context: android.content.Context,
    settings: SettingsBindings,
    controller: LiveRoomStateHolder,
    playing: Boolean,
    audioOnly: Boolean,
    roomOffline: Boolean,
    playerBounds: android.graphics.Rect?,
) {
    val liveActivity = activity as? LiveRoomActivity ?: return
    val autoEnter = settings.backgroundPlay && settings.backgroundPip && !audioOnly && !roomOffline && playing
    LaunchedEffect(playing, autoEnter, playerBounds) {
        val params = com.aritxonly.bdfun.playback.buildLivePipParams(context, playing, autoEnter, playerBounds)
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
private fun LiveRoomBackgroundBridge(
    activity: ComponentActivity,
    context: android.content.Context,
    requestedRoomId: Long,
    settings: SettingsBindings,
    controller: LiveRoomStateHolder,
    playback: LivePlaybackRuntime,
    liveController: PlaybackController,
    audioOnly: Boolean,
    roomOffline: Boolean,
) {
    val ownerToken = remember { Any() }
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
            playback.setPlaybackCommandListener(null)
            (activity as? LiveRoomActivity)?.liveAudioOnlyActive = false
            AppGraph.backgroundPlayback.updateAudioOnlyMode(false)
            val snapshot = controller.state.value.playback
            val shouldHandOff = activity.isFinishing &&
                !activity.isChangingConfigurations &&
                !snapshot.roomOffline &&
                snapshot.playing &&
                (snapshot.audioOnly || settings.backgroundPlay || settings.continueAfterVideoExit)
            if (shouldHandOff) {
                val currentRoom = controller.displayRoom
                val handOffRoomId = currentRoom.roomId.takeIf { it > 0L } ?: requestedRoomId
                controller.close(releasePlayback = false)
                playback.setVideoEnabled(false)
                AppGraph.backgroundPlayback.adoptLive(
                    exo = liveController,
                    roomId = handOffRoomId,
                    title = currentRoom.title.ifBlank { "直播中" },
                    author = currentRoom.uname.ifBlank { "HyperBili 直播" },
                    cover = currentRoom.cover.ifBlank { currentRoom.face },
                    context = context,
                    audioOnly = snapshot.audioOnly,
                )
            } else {
                AppGraph.backgroundPlayback.detach(ownerToken)
                controller.close(releasePlayback = true)
            }
        }
    }
}

@Composable
private fun LiveRoomLifecycleEffects(
    activity: ComponentActivity,
    controller: LiveRoomStateHolder,
    playback: LivePlayback,
    liveController: PlaybackController,
    audioOnlyProvider: () -> Boolean,
    backgroundPlayProvider: () -> Boolean,
) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, activity, controller, playback, liveController) {
        val observer = LifecycleEventObserver { _, event ->
            val audioOnly = audioOnlyProvider()
            val inPip = activity.isInPictureInPictureMode
            when (event) {
                Lifecycle.Event.ON_STOP -> if (!activity.isFinishing) {
                    if (audioOnly || backgroundPlayProvider() || inPip) {
                        playback.setVideoEnabled(resolveEffectiveVideoTrackEnabled(audioOnly, inBackground = true, inPip = inPip))
                        if (!inPip) liveController.setBackgroundAudioOnly(true)
                    } else if (controller.state.value.playback.playing) {
                        controller.togglePlaying()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    liveController.setBackgroundAudioOnly(audioOnly)
                    playback.setVideoEnabled(resolveEffectiveVideoTrackEnabled(audioOnly, inBackground = false, inPip = inPip))
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun LiveRoomWindowEffects(activity: ComponentActivity, playing: Boolean) {
    DisposableEffect(playing) {
        val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (playing) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
        onDispose { activity.window.clearFlags(flag) }
    }
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val isTablet = com.aritxonly.bdfun.core.domain.isTabletDevice(config.smallestScreenWidthDp)
    BackHandler(enabled = isLandscape && !isTablet) {
        activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}

private fun toggleLiveFullscreen(activity: ComponentActivity) {
    activity.requestedOrientation = if (activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    } else if (AppGraph.settings.autoRotate) {
        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
}

internal fun isPortraitStream(decodedRatio: Float, portraitHint: Boolean): Boolean {
    return if (decodedRatio.isFinite() && decodedRatio > 0f) decodedRatio < 1f else portraitHint
}

@Composable
private fun LivePortraitOrientationEffect(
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
