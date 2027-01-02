package com.aritxonly.bdfun

import android.content.Context
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.application.WindowScene
import com.aritxonly.bdfun.feature.live.application.LiveRoomStateHolder
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.playback.buildLivePipParams
import com.aritxonly.bdfun.ui.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun LiveRoomTheme(settings: SettingsBindings, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSettingsBindings provides settings,
        LocalRichTextDependencies provides AppGraph.richTextDependencies,
        LocalCollectionDependencies provides AppGraph.collectionDependencies,
    ) {
        BindHapticIntensity(settings)
        BdFunTheme(
            dark = true,
            lightColors = hyperLightColors(settings.colorStyle),
            darkColors = hyperDarkColors(settings.colorStyle),
            materialColors = appMaterialColors(dark = true, style = settings.colorStyle),
            blurEnabled = settings.blurEnabled, refractionEnabled = settings.refractionEnabled, fontScale = settings.fontScale,
            hapticsEnabled = settings.vibrationEnabled,
            predictiveBackEnabled = settings.predictiveBackEnabled,
            colorStyle = settings.colorStyle,
            animationsEnabled = settings.animationsEnabled,
        ) { WithOfficialMiuixGlass { content() } }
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
    val lifecycleState = liveActivity?.pageLifecycle?.state?.collectAsStateWithLifecycle()?.value
    val inPip = lifecycleState?.inPip == true
    val portrait = LivePortraitOrientationEffect(playback, controller)
    LaunchedEffect(liveActivity, portrait, settings.autoRotate) {
        liveActivity?.playbackWindow?.updateScene(
            WindowScene.Live(portraitStream = portrait, autoRotate = settings.autoRotate),
        )
    }
    val (liked, onLikeTriggered) = rememberLiveRoomLikeTrigger(controller, scope, context)
    var playerBounds by remember { mutableStateOf<Rect?>(null) }
    LiveRoomBackgroundBridge(
        activity = activity, context = context, requestedRoomId = requestedRoomId,
        controller = controller, playback = playback, liveController = liveController,
        playing = state.playback.playing, audioOnly = state.playback.audioOnly,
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
    BindLiveRoomBackHandler(activity, liveActivity, portrait)
    val actions = buildLiveRoomActions(
        activity = activity, liveActivity = liveActivity, context = context, scope = scope,
        controller = controller, playerBoundsProvider = { playerBounds },
        onPlayerBoundsChanged = { playerBounds = it },
        onLikeTriggered = onLikeTriggered,
    )
    CompositionLocalProvider(LocalPlaybackWindowCoordinator provides liveActivity?.playbackWindow) {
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
                    inPipMode = inPip,
                ),
            ),
            actions = actions,
            player = if (state.playback.url != null) playback else null,
        )
    }
}

@Composable
private fun BindLiveRoomBackHandler(
    activity: ComponentActivity,
    liveActivity: LiveRoomActivity?,
    portrait: Boolean,
) {
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE && !portrait
    FingerBackHandler(
        enabled = true,
        onPreview = { if (!landscape) liveActivity?.activitySlide?.preview(it) },
        onCancel = { liveActivity?.activitySlide?.cancelPreview() },
        onCommit = {
            if (liveActivity == null) {
                activity.finish()
            } else if (!liveActivity.playbackWindow.handleBack()) {
                liveActivity.exitLivePage()
            }
        },
    )
}

@Composable
private fun rememberLiveRoomLikeTrigger(
    controller: LiveRoomStateHolder,
    scope: CoroutineScope,
    context: Context,
): Pair<Boolean, () -> Unit> {
    var liked by remember(controller) { mutableStateOf(false) }
    var confirmed by remember(controller) { mutableStateOf(false) }
    var pendingLikes by remember(controller) { mutableIntStateOf(0) }
    var likeJob by remember(controller) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val onLike = {
        liked = true
        pendingLikes++
        if (likeJob?.isActive != true) likeJob = scope.launch {
            while (pendingLikes > 0) {
                delay(800)
                val count = pendingLikes
                pendingLikes = 0
                val result = controller.likeRoom(count) { confirmed = true }
                liked = confirmed || pendingLikes > 0
                result?.let(context::showToast)
            }
        }
        Unit
    }
    return liked to onLike
}

private fun buildLiveRoomActions(
    activity: ComponentActivity,
    liveActivity: LiveRoomActivity?,
    context: Context,
    scope: CoroutineScope,
    controller: LiveRoomStateHolder,
    playerBoundsProvider: () -> Rect?,
    onPlayerBoundsChanged: (Rect) -> Unit,
    onLikeTriggered: () -> Unit,
): LiveRoomActions = LiveRoomActions(
    onSend = { text -> scope.launch { controller.sendMessage(text)?.let(context::showToast) } },
    onLike = onLikeTriggered,
    onBack = { if (liveActivity != null) liveActivity.exitLivePage() else activity.finish() },
    onSelectQuality = { qn -> if (qn != controller.state.value.playback.quality) controller.reload(qn) },
    onTogglePlay = controller::togglePlaying,
    onToggleDanmaku = controller::toggleDanmaku,
    onToggleFullscreen = { liveActivity?.playbackWindow?.toggleOrientation() },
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
                val entered = liveActivity?.let {
                    it.latestPipParams = params
                    it.pageLifecycle.requestPictureInPicture()
                } == true
                if (!entered) {
                    context.showToast("当前设备暂不支持画中画")
                }
            }
        },
        onPlayerBoundsChanged = onPlayerBoundsChanged,
    ),
)

internal fun isPortraitStream(decodedRatio: Float, portraitHint: Boolean): Boolean =
    if (decodedRatio.isFinite() && decodedRatio > 0f) decodedRatio < 1f else portraitHint
