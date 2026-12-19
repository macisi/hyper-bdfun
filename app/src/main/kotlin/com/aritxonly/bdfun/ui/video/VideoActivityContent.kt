package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.graphics.Rect
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aritxonly.bdfun.TeakOneTake
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.appPageBackground
import com.aritxonly.bdfun.discardTransitionParents
import com.aritxonly.bdfun.core.domain.isCompactFreeformWindow
import com.aritxonly.bdfun.core.domain.resolveVideoWindowDisplayMode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingStateHolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun VideoActivityContent(
    isLoggedIn: () -> Boolean, settings: SettingsBindings,
    route: Route.Video?, requestedBvid: String?, requestedAid: Long,
    pipMode: Boolean, host: VideoActivityHostActions, browsing: VideoBrowsingStateHolder,
    multiWindowMode: Boolean = false,
) {
    val page = LocalVideoPageState.current
    val directFeed = rememberDirectPortraitFeed(browsing, settings)
    val initialVideo = if (directFeed != null) {
        directFeed.items.value.firstOrNull() ?: return
    } else rememberVideoActivityEntry(route?.snapshot, requestedBvid, requestedAid, host, page.dependencies.controllers) ?: return
    LaunchedEffect(initialVideo) { browsing.start(initialVideo) }
    val session by browsing.state.collectAsStateWithLifecycle()
    val video = session.current?.video ?: initialVideo
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = TeakOneTake.findActivity(context) as? VideoActivity
    val detailList = rememberBrowsingDetailList(video, session.restoredAnchor)
    var returning by remember { mutableStateOf(false) }
    val back = {
        val next = browsing.snapshotAfterBack()
        if (!returning) {
            if (next == null) {
                activity?.discardTransitionParents()
                host.onBack()
            } else {
                returning = true
                navigateBackInVideoSession(activity, next) {
                    page.pauseAll(allowResume = false)
                    browsing.restore(next)
                    returning = false
                }
            }
        }
        Unit
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pauseAndOpen: (VideoItem, Boolean) -> Boolean = { item, force ->
        val opened = browsing.open(item, force)
        if (opened) page.pauseAll(allowResume = false)
        opened
    }
    val relatedTransition = rememberRelatedVideoTransition(activity, browsing, detailList) { next ->
        page.pauseAll(allowResume = false)
        browsing.restore(next)
    }
    val navigation = VideoBrowsingPageActions(
        onBack = back,
        onOpenRelated = pauseAndOpen,
        hasPreviousVideo = session.backStack.size > 1 || host.openedFromVideoPage(),
        isCellular = host.isCellular,
        onRemoveVisit = { browsing.remove(it) },
        playRelatedTransition = relatedTransition,
    )
    val ui = remember { VideoActivityPageStateHolder(page.autoNextRequest) }
    BindVideoActivityQueue(video, ui, host, page.dependencies.queue) { page.autoNextRequest }
    val initialRoute = route.takeIf { video.bvid == initialVideo.bvid && video.aid == initialVideo.aid }
    val commentRequest = if (session.visits.size <= 1 && initialRoute != null) {
        Triple(initialRoute.commentRoot, initialRoute.commentTarget, initialRoute.seekMs)
    } else Triple(0L, 0L, 0L)
    val scene = VideoActivityScene(video, commentRequest, initialRoute?.epId ?: 0L, initialRoute?.seasonId ?: 0L)
    PortraitVideoPager(video, browsing, pipMode, host.isCellular, settings, isLoggedIn, directFeed, host.onBack) {
        CompositionLocalProvider(LocalVideoDetailListState provides detailList) {
            VideoBrowsingScene(isLoggedIn, settings, scene, pipMode, host, ui, navigation, session, multiWindowMode) { item, bounds, dismiss ->
                val next = browsing.snapshotAfterOpen(item, forceAutoPlay = true)
                when {
                    next == null -> dismiss()
                    activity == null -> {
                        dismiss()
                        navigation.onOpenRelated(item, true)
                    }
                    else -> {
                        val radius = with(density) { (if (settings.homeCardStyle == 1) 14.dp else 16.dp).toPx() }
                        TeakOneTake.openBrowsingVideo(activity, bounds, radius, next) {
                            dismiss()
                            navigation.onOpenRelated(item, true)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun VideoBrowsingScene(
    isLoggedIn: () -> Boolean, settings: SettingsBindings, scene: VideoActivityScene, pipMode: Boolean,
    host: VideoActivityHostActions, ui: VideoActivityPageStateHolder, navigation: VideoBrowsingPageActions,
    session: VideoBrowsingState,
    multiWindowMode: Boolean = false,
    onStackSelect: (VideoItem, Rect?, () -> Unit) -> Unit,
) {
    val page = LocalVideoPageState.current
    var stackVisible by remember { mutableStateOf(false) }
    var stackTransitioning by remember { mutableStateOf(false) }
    // 竖屏首帧早于详情页发布全屏状态，不能让详情的渐变和标签栏先画出来再淡出。
    val portrait = LocalPortraitMode.current?.active == true
    val fullscreen = portrait || page.playerUi.fullscreen || pipMode
    val transitionAlpha = rememberManualProgress(if (fullscreen) 0f else 1f, 200f)
    // 进入全屏时详情渐变和 Tab 必须立刻消失，不能跟着过渡在播放器上闪一下；
    // 只有退出全屏才播放 200ms 淡入。
    val alpha = if (portrait || fullscreen) 0f else transitionAlpha
    val pager = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = if (scene.commentRequest.first > 0L) 1 else 0, pageCount = { 2 },
    )
    val scope = rememberCoroutineScope()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val canOpenStack = !pipMode && (!fullscreen ||
        configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
    LaunchedEffect(fullscreen, canOpenStack) { stackVisible = false }
    BindBrowsingPageChange(scene.video, session.visits.size > 1, ui, pager)
    val smallestWidthDp = configuration.smallestScreenWidthDp
    val statusBarDp = rememberStatusBarTop()
    val immersive = portrait || settings.videoImmersiveStatusBar
    val playerTopInset = if (immersive) 0.dp else statusBarDp
    BindVideoActivityWindow(immersive, ui, host)
    val contentBackdrop = rememberVideoBrowsingContentBackdrop(settings)
    val commentThreadOverlayHost = remember { CommentThreadOverlayHost() }
    val detailBackProgress = remember { Animatable(0f) }
    var detailBackEdgeLeft by remember { mutableStateOf(false) }
    BindVideoDetailPredictiveBack(
        enabled = !fullscreen && !portrait && !stackVisible && !multiWindowMode,
        videoKey = scene.video.bvid,
        inSessionHistory = session.backStack.size > 1,
        progress = detailBackProgress,
        onEdgeChanged = { detailBackEdgeLeft = it },
        onBack = navigation.onBack,
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val freeform = rememberFreeformWindowState(multiWindowMode, pipMode, maxWidth.value, maxHeight.value)
        val hideDetailChrome = fullscreen || freeform.isFreeformCanvas
        val paneLayout = resolveVideoPaneLayout(maxWidth.value, maxHeight.value, smallestWidthDp)
        val layout = VideoActivityLayout(
            paneLayout, statusBarDp, fullscreen, pipMode,
            if (freeform.isFreeformCanvas) 0f else alpha, playerTopInset, freeform,
        )
        androidx.compose.runtime.SideEffect { host.syncSystemBars(layout.splitPanes) }
        CompositionLocalProvider(
            LocalCommentThreadOverlayHost provides commentThreadOverlayHost,
            LocalRelatedVideoTransition provides navigation.playRelatedTransition,
            LocalOpenVideoStack provides (if (canOpenStack && !freeform.isFreeformCanvas && session.current != null) {
                { stackVisible = true }
            } else null),
        ) {
            Box(Modifier.fillMaxSize().videoDetailBackGesture(detailBackProgress, detailBackEdgeLeft)) {
                TeakActivityScaffold(
                    settings = settings, onBack = navigation.onBack,
                    options = ActivityPageOptions(backRevealed = false, showBackButton = false,
                        showTopBar = false, showScrollTop = !hideDetailChrome, customMorphMenuHost = !hideDetailChrome && !pipMode),
                    disc = ActivityDiscOptions(showBackgroundDisc = false),
                    slots = ActivityPageSlots(
                        bottomShade = false,
                        overlay = { VideoActivityOverlay(layout, ui, pager, scope) },
                        topOverlay = {
                            VideoActivityStackOverlay(
                                visible = stackVisible && canOpenStack, fullscreen = fullscreen,
                                transitioning = stackTransitioning, largeCards = settings.homeCardStyle == 1,
                                session = session, navigation = navigation,
                                onDismiss = { if (!stackTransitioning) stackVisible = false },
                                onSetTransitioning = { stackTransitioning = it },
                                onFinishDismiss = { stackVisible = false; stackTransitioning = false },
                                onStackSelect = onStackSelect,
                            )
                        },
                    ),
                ) {
                    VideoActivityBody(isLoggedIn, settings, scene, layout, ui, pager, scope, navigation,
                        contentBackdrop = contentBackdrop,
                        forceAutoPlay = session.current?.forceAutoPlay == true || LocalPortraitMode.current?.directExit != null)
                }
            }
        }
    }
}

@Composable
private fun VideoActivityStackOverlay(
    visible: Boolean, fullscreen: Boolean, transitioning: Boolean, largeCards: Boolean,
    session: VideoBrowsingState, navigation: VideoBrowsingPageActions,
    onDismiss: () -> Unit, onSetTransitioning: (Boolean) -> Unit, onFinishDismiss: () -> Unit,
    onStackSelect: (VideoItem, Rect?, () -> Unit) -> Unit,
) {
    VideoBrowsingStack(
        visible = visible, animateSelection = !fullscreen, session = session, largeCards = largeCards,
        onDismiss = onDismiss, onRemove = navigation.onRemoveVisit,
        onSelect = { item, bounds ->
            if (fullscreen) {
                onFinishDismiss()
                navigation.onOpenRelated(item, true)
            } else if (!transitioning) {
                onSetTransitioning(true)
                onStackSelect(item, bounds, onFinishDismiss)
            }
        },
    )
}

@Composable
private fun rememberFreeformWindowState(
    multiWindowMode: Boolean,
    pipMode: Boolean,
    widthDp: Float,
    heightDp: Float,
): HyperFreeformWindowState {
    var manualFullPageOverride by remember { mutableStateOf(false) }
    val compactFreeform = isCompactFreeformWindow(multiWindowMode, widthDp, heightDp)
    LaunchedEffect(compactFreeform) {
        if (!compactFreeform) manualFullPageOverride = false
    }
    val mode = resolveVideoWindowDisplayMode(
        isInPictureInPictureMode = pipMode,
        isInMultiWindowMode = multiWindowMode,
        widthDp = widthDp,
        heightDp = heightDp,
        manualFullPageOverride = manualFullPageOverride,
    )
    return HyperFreeformWindowState(mode = mode, onRestoreFullPage = { manualFullPageOverride = true })
}

private fun Modifier.videoDetailBackGesture(progress: Animatable<Float, *>, edgeLeft: Boolean): Modifier =
    graphicsLayer {
        val p = progress.value.coerceIn(0f, 1f)
        if (p > 0f) {
            val scale = 1f - 0.08f * p
            scaleX = scale
            scaleY = scale
            translationX = (if (edgeLeft) 1f else -1f) * 18.dp.toPx() * p
            translationY = 12.dp.toPx() * p
            alpha = 1f - 0.12f * p
            shape = RoundedCornerShape(28.dp * p)
            clip = true
        }
    }

@Composable
private fun BindVideoDetailPredictiveBack(
    enabled: Boolean,
    videoKey: String,
    inSessionHistory: Boolean,
    progress: Animatable<Float, *>,
    onEdgeChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(videoKey) { progress.snapTo(0f) }
    PredictiveBackHandler(enabled = enabled) { events ->
        try {
            events.collect { event ->
                onEdgeChanged(event.swipeEdge == BackEventCompat.EDGE_LEFT)
                progress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            onBack()
            if (inSessionHistory) progress.snapTo(0f)
        } catch (cancelled: CancellationException) {
            scope.launch { progress.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
            throw cancelled
        }
    }
}

@Composable
private fun rememberVideoBrowsingContentBackdrop(settings: SettingsBindings): top.yukonga.miuix.kmp.blur.LayerBackdrop {
    // Tab 只采播放器下方的内容，避免整个视频层参与离屏合成。
    val dark = when (settings.darkMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val contentBackground = appPageBackground(dark)
    return top.yukonga.miuix.kmp.blur.rememberLayerBackdrop {
        drawRect(contentBackground)
        drawContent()
    }
}

@Composable
private fun BindBrowsingPageChange(
    video: VideoItem, switched: Boolean, ui: VideoActivityPageStateHolder,
    pager: androidx.compose.foundation.pager.PagerState,
) {
    LaunchedEffect(video) {
        if (!switched) return@LaunchedEffect
        ui.comments.value = null
        ui.commentCount.value = 0L
        ui.danmakuInputOpen.value = false
        pager.scrollToPage(0)
    }
}

@Composable
private fun rememberRelatedVideoTransition(
    activity: VideoActivity?, browsing: VideoBrowsingStateHolder,
    detailList: androidx.compose.foundation.lazy.LazyListState,
    onOpen: (VideoBrowsingState) -> Unit,
): (VideoItem, Rect?, Float, Boolean) -> Unit {
    var opening by remember { mutableStateOf(false) }
    // 厂商相关推荐转场会保留父 Activity，返回父页时组合不会重建，
    // 这里必须在重新可见时解锁，否则父页的相关推荐再也点不动。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) opening = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return action@{ item, bounds, radius, fromPlaybackEnd ->
        if (opening) return@action
        val from = browsing.state.value.current?.key
        val anchor = if (activity != null && from != null && bounds != null) {
            captureVideoReturnAnchor(activity, from, bounds, detailList)
        } else null
        val next = browsing.snapshotAfterOpen(item, forceAutoPlay = fromPlaybackEnd, returnAnchor = anchor) ?: return@action
        if (activity == null) {
            onOpen(next)
        } else {
            opening = true
            TeakOneTake.openBrowsingVideo(
                activity, bounds, radius, next, useNativeReturn = true,
                // 播完推荐叠在黑色播放器上，普通相关推荐则叠在详情页底色上。
                foregroundColor = if (fromPlaybackEnd) android.graphics.Color.BLACK else activity.oneTakeWindowBackgroundColor(),
            ) {
                opening = false
                if (!activity.isFinishing) onOpen(next)
            }
        }
    }
}
