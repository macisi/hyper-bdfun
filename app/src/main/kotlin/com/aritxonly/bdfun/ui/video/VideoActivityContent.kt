package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.graphics.Rect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aritxonly.bdfun.TeakOneTake
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.appPageBackground
import com.aritxonly.bdfun.discardTransitionParents
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingStateHolder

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
        logVideoBackAction(page.dependencies.log, "navigation.onBack", video.bvid, next == null, returning, session.backStack.size, host.openedFromVideoPage(), activity?.browsing?.transitionParent?.get() != null)
        if (!returning) {
            if (next == null) {
                activity?.discardTransitionParents()
                host.onBack()
            } else {
                returning = true
                navigateBackInVideoSession(activity, next, page.dependencies.log) {
                    page.pauseAll(allowResume = false)
                    browsing.restore(next)
                    returning = false
                }
            }
        }
        Unit
    }
    val onRemoveVisit: (String) -> Unit = { key -> removeVisitAndClearStaleOrigin(activity, browsing, key) }
    DisposableEffect(activity, back) { activity?.activeBackHandler = back; onDispose { if (activity?.activeBackHandler === back) activity?.activeBackHandler = null } }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pauseAndOpen: (VideoItem, Boolean) -> Boolean = { item, force -> browsing.open(item, force).also { if (it) page.pauseAll(allowResume = false) } }
    val relatedTransition = rememberRelatedVideoTransition(activity, browsing, detailList) { next -> page.pauseAll(allowResume = false); browsing.restore(next) }
    val navigation = VideoBrowsingPageActions(
        onBack = back, onOpenRelated = pauseAndOpen,
        hasPreviousVideo = session.backStack.size > 1 || host.openedFromVideoPage(),
        isCellular = host.isCellular, onRemoveVisit = onRemoveVisit, playRelatedTransition = relatedTransition,
    )
    val ui = remember { VideoActivityPageStateHolder(page.autoNextRequest) }
    val reclaimingDetached = remember(video.bvid) {
        page.dependencies.background.matchesDetachedVideo(video.bvid)
    }
    BindVideoActivityQueue(
        video, ui, host, page.dependencies.queue, { page.autoNextRequest },
        loopMode = { settings.loopMode },
        preserveQueue = reclaimingDetached,
        onQueueCleared = page.dependencies.listenHooks.clearListSelection,
        consumeAutoNextTarget = page::consumeAutoNextTarget,
        onBeforeOpenNext = { if (page.audioOnly) page.dependencies.listenHooks.requestNextEntryAudioOnly() },
    )
    val initialRoute = route.takeIf { video.bvid == initialVideo.bvid && video.aid == initialVideo.aid }
    val commentRequest = if (session.visits.size <= 1 && initialRoute != null) {
        Triple(initialRoute.commentRoot, initialRoute.commentTarget, initialRoute.seekMs)
    } else Triple(0L, 0L, 0L)
    val scene = VideoActivityScene(video, commentRequest, resolveVideoEpisodeId(initialRoute?.epId ?: 0L, video), initialRoute?.seasonId ?: 0L)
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

private fun removeVisitAndClearStaleOrigin(activity: VideoActivity?, browsing: VideoBrowsingStateHolder, key: String) {
    browsing.remove(key)
    val hasParent = activity?.browsing?.transitionParent?.get()?.takeUnless { it.isFinishing || it.isDestroyed } != null
    if (!hasParent && browsing.state.value.backStack.size <= 1 && activity?.intent?.getBooleanExtra("rootFromVideoPage", false) != true) {
        activity?.intent?.removeExtra("fromVideoPage")
    }
}

private data class VideoBrowsingSceneChrome(
    val fullscreen: Boolean,
    val portrait: Boolean,
    val alpha: Float,
    val statusBarDp: androidx.compose.ui.unit.Dp,
    val playerTopInset: androidx.compose.ui.unit.Dp,
    val smallestWidthDp: Int,
    val canOpenStack: Boolean,
    val multiWindowMode: Boolean,
    val pipMode: Boolean,
)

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
    val windowState = LocalPlaybackWindowCoordinator.current?.state?.collectAsStateWithLifecycle()?.value
    // 竖屏首帧早于详情页发布全屏状态，不能让详情的渐变和标签栏先画出来再淡出。
    val portrait = LocalPortraitMode.current?.active == true
    val fullscreen = portrait || windowState?.fullscreen == true || pipMode
    val transitionAlpha = rememberManualProgress(if (fullscreen) 0f else 1f, 200f)
    // 进入全屏时详情渐变和 Tab 必须立刻消失，不能跟着过渡在播放器上闪一下；
    // 只有退出全屏才播放 200ms 淡入。
    val alpha = if (portrait || fullscreen) 0f else transitionAlpha
    val defaultDetailPage = if (settings.defaultVideoComments) 1 else 0
    val pager = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = if (scene.commentRequest.first > 0L) 1 else defaultDetailPage, pageCount = { 2 },
    )
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val canOpenStack = !pipMode && (!fullscreen ||
        configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
    BindBrowsingPageChange(scene.video, session.visits.size > 1, defaultDetailPage, ui, pager)
    val statusBarDp = rememberStatusBarTop()
    val immersive = portrait || settings.videoImmersiveStatusBar
    BindVideoActivityWindow(ui)
    val chrome = VideoBrowsingSceneChrome(
        fullscreen = fullscreen,
        portrait = portrait,
        alpha = alpha,
        statusBarDp = statusBarDp,
        playerTopInset = if (immersive) 0.dp else statusBarDp,
        smallestWidthDp = configuration.smallestScreenWidthDp,
        canOpenStack = canOpenStack,
        multiWindowMode = multiWindowMode,
        pipMode = pipMode,
    )
    VideoBrowsingStage(
        isLoggedIn = isLoggedIn,
        settings = settings,
        scene = scene,
        chrome = chrome,
        host = host,
        ui = ui,
        navigation = navigation,
        session = session,
        pager = pager,
        onStackSelect = onStackSelect,
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun VideoBrowsingStage(
    isLoggedIn: () -> Boolean, settings: SettingsBindings, scene: VideoActivityScene,
    chrome: VideoBrowsingSceneChrome, host: VideoActivityHostActions, ui: VideoActivityPageStateHolder,
    navigation: VideoBrowsingPageActions, session: VideoBrowsingState,
    pager: androidx.compose.foundation.pager.PagerState,
    onStackSelect: (VideoItem, Rect?, () -> Unit) -> Unit,
) {
    var stackVisible by remember { mutableStateOf(false) }
    var stackTransitioning by remember { mutableStateOf(false) }
    var theaterMode by remember { mutableStateOf(false) }
    LaunchedEffect(chrome.fullscreen, chrome.canOpenStack) { stackVisible = false }
    val scope = rememberCoroutineScope()
    val exitLog = LocalVideoExitLogger.current
    val contentBackdrop = rememberVideoBrowsingContentBackdrop(settings)
    val commentThreadOverlayHost = remember { CommentThreadOverlayHost() }
    val backModifier = rememberVideoDetailBackModifier(
        enabled = !chrome.fullscreen && !chrome.portrait && !stackVisible && !chrome.multiWindowMode && !theaterMode,
        videoKey = scene.video.bvid,
        inSessionHistory = session.backStack.size > 1,
        onBack = { exitLog?.invoke("VIDEO_EXIT", "predictiveBack bvid=${scene.video.bvid} backStackSize=${session.backStack.size}"); navigation.onBack() },
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val freeform = rememberFreeformWindowState(chrome.multiWindowMode, chrome.pipMode, maxWidth.value, maxHeight.value)
        val rawLayout = resolveVideoPaneLayout(maxWidth.value, maxHeight.value, chrome.smallestWidthDp)
        val canUseTheater = rawLayout.isSplit && !chrome.fullscreen && !chrome.pipMode && !freeform.isFreeformCanvas
        LaunchedEffect(canUseTheater) { if (!canUseTheater && theaterMode) theaterMode = false }
        BindVideoBrowsingBackHandlers(canUseTheater && theaterMode, { theaterMode = false },
            chrome.multiWindowMode && !chrome.fullscreen && !chrome.portrait && !stackVisible && !theaterMode,
            exitLog, scene.video.bvid, session.backStack.size, navigation.onBack)
        val paneLayout = resolveVideoPaneLayout(
            maxWidth.value, maxHeight.value, chrome.smallestWidthDp, theaterCollapsed = canUseTheater && theaterMode,
        )
        val hideDetailChrome = chrome.fullscreen || freeform.isFreeformCanvas || paneLayout.isTheaterWindow
        val layout = VideoActivityLayout(
            paneLayout, chrome.statusBarDp, chrome.fullscreen, chrome.pipMode,
            if (freeform.isFreeformCanvas || paneLayout.isTheaterWindow) 0f else chrome.alpha,
            chrome.playerTopInset, freeform,
        )
        val theaterControl = if (canUseTheater) {
            VideoTheaterPaneControl(active = theaterMode) { theaterMode = !theaterMode }
        } else null
        BindVideoWindowScene(LocalVideoPageState.current.portraitVideo, chrome.portrait, settings, layout.splitPanes)
        CompositionLocalProvider(
            LocalCommentThreadOverlayHost provides commentThreadOverlayHost,
            LocalRelatedVideoTransition provides navigation.playRelatedTransition,
            LocalVideoTheaterPaneControl provides theaterControl,
            LocalOpenVideoStack provides (if (chrome.canOpenStack && !freeform.isFreeformCanvas && session.current != null) {
                { stackVisible = true }
            } else null),
        ) {
            VideoBrowsingSceneScaffold(
                settings, layout, ui, pager, scope, navigation,
                hideDetailChrome = hideDetailChrome, pipMode = chrome.pipMode, backModifier = backModifier,
                topOverlay = {
                    VideoActivityStackOverlay(
                        visible = stackVisible && chrome.canOpenStack && !freeform.isFreeformCanvas,
                        fullscreen = layout.fullscreen, transitioning = stackTransitioning,
                        largeCards = settings.homeCardStyle == 1, session = session, navigation = navigation,
                        onDismiss = { if (!stackTransitioning) stackVisible = false },
                        onSetTransitioning = { stackTransitioning = it },
                        onFinishDismiss = { stackVisible = false; stackTransitioning = false },
                        onStackSelect = onStackSelect,
                    )
                },
                body = {
                    VideoActivityBody(
                        isLoggedIn, settings, scene, layout, ui, pager, scope, navigation,
                        contentBackdrop = contentBackdrop,
                        forceAutoPlay = session.current?.forceAutoPlay == true || LocalPortraitMode.current?.directExit != null,
                    )
                },
            )
        }
    }
}

@Composable
private fun VideoBrowsingSceneScaffold(
    settings: SettingsBindings,
    layout: VideoActivityLayout,
    ui: VideoActivityPageStateHolder,
    pager: androidx.compose.foundation.pager.PagerState,
    scope: kotlinx.coroutines.CoroutineScope,
    navigation: VideoBrowsingPageActions,
    hideDetailChrome: Boolean,
    pipMode: Boolean,
    backModifier: Modifier,
    topOverlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
    body: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().then(backModifier)) {
        TeakActivityScaffold(
            settings = settings, onBack = navigation.onBack,
            options = ActivityPageOptions(backRevealed = false, showBackButton = false,
                showTopBar = false, showScrollTop = !hideDetailChrome, customMorphMenuHost = !hideDetailChrome && !pipMode),
            disc = ActivityDiscOptions(showBackgroundDisc = false),
            slots = ActivityPageSlots(
                bottomShade = false,
                overlay = { VideoActivityOverlay(layout, ui, pager, scope) },
                topOverlay = topOverlay,
            ),
        ) {
            body()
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
    val page = LocalVideoPageState.current
    VideoBrowsingStack(
        visible = visible, animateSelection = !fullscreen, session = session, largeCards = largeCards,
        onDismiss = onDismiss, onRemove = navigation.onRemoveVisit,
        onSelect = { item, bounds ->
            if (fullscreen) {
                onFinishDismiss()
                navigation.onOpenRelated(item, true)
            } else if (!transitioning) {
                page.pauseAll(allowResume = false)
                onSetTransitioning(true)
                onStackSelect(item, bounds, onFinishDismiss)
            }
        },
    )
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
    video: VideoItem, switched: Boolean, defaultPage: Int, ui: VideoActivityPageStateHolder,
    pager: androidx.compose.foundation.pager.PagerState,
) {
    LaunchedEffect(video) {
        if (!switched) return@LaunchedEffect
        ui.comments.value = null
        ui.commentCount.value = 0L
        ui.danmakuInputOpen.value = false
        pager.scrollToPage(defaultPage)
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
    val page = LocalVideoPageState.current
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
            page.pauseAll(allowResume = true)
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
