package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.graphics.Rect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.AndroidVideoBrowsingTransitionAdapter
import com.aritxonly.bdfun.TeakOneTake
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingSession
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun VideoActivityContent(
    isLoggedIn: () -> Boolean, settings: SettingsBindings,
    route: Route.Video?, requestedBvid: String?, requestedAid: Long,
    pipMode: Boolean, host: VideoActivityHostActions, browsing: VideoBrowsingSession,
    rootOpenedFromPlayer: Boolean = false,
    rootSeasonId: Long = 0L,
    multiWindowMode: Boolean = false,
) {
    val page = LocalVideoPageState.current
    val directFeed = rememberDirectPortraitFeed(browsing, settings)
    val initialVideo = if (directFeed != null) {
        directFeed.items.value.firstOrNull() ?: return
    } else rememberVideoActivityEntry(route?.snapshot, requestedBvid, requestedAid, host, page.dependencies.controllers) ?: return
    LaunchedEffect(initialVideo, rootOpenedFromPlayer, rootSeasonId) {
        browsing.start(initialVideo, rootOpenedFromPlayer, rootSeasonId)
    }
    val session by browsing.state.collectAsStateWithLifecycle()
    val video = session.current?.video ?: initialVideo
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = TeakOneTake.findActivity(context) as? VideoActivity
    val detailList = rememberBrowsingDetailList(video, session.restoredAnchor)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val stackRadiusPx = with(density) { (if (settings.homeCardStyle == 1) 14.dp else 16.dp).toPx() }
    val (navigation, onStackSelect) = rememberVideoBrowsingNavigation(
        activity = activity,
        browsing = browsing,
        detailList = detailList,
        stackRadiusPx = stackRadiusPx,
        host = host,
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
            VideoBrowsingScene(isLoggedIn, settings, scene, pipMode, host, ui, navigation, session, multiWindowMode, onStackSelect)
        }
    }
}

@Composable
private fun rememberVideoBrowsingNavigation(
    activity: VideoActivity?,
    browsing: VideoBrowsingSession,
    detailList: androidx.compose.foundation.lazy.LazyListState,
    stackRadiusPx: Float,
    host: VideoActivityHostActions,
): Pair<VideoBrowsingPageActions, (VideoItem, Rect?, () -> Unit) -> Unit> {
    val page = LocalVideoPageState.current
    val latestHostOnBack by rememberUpdatedState(host.onBack)
    val latestPage by rememberUpdatedState(page)
    val makePort: (() -> Rect?, () -> Float) -> AndroidVideoBrowsingTransitionAdapter = remember(activity) {
        { bounds, radius ->
            AndroidVideoBrowsingTransitionAdapter(
                activity = activity,
                anchorBounds = bounds,
                radiusPx = radius,
                onPauseForInPlace = { latestPage.pauseAll(allowResume = false) },
                onPauseBeforeTransition = { latestPage.pauseAll(allowResume = true) },
                onExitRootPage = { latestHostOnBack() },
            )
        }
    }
    val back: () -> Unit = remember(activity, browsing, makePort) {
        { browsing.navigateBack(makePort({ null }, { 0f }), latestPage.dependencies.log) }
    }
    DisposableEffect(activity, back) {
        val hostActivity = activity ?: return@DisposableEffect onDispose {}
        hostActivity.activeBackHandler = back
        onDispose { if (hostActivity.activeBackHandler === back) hostActivity.activeBackHandler = null }
    }
    val navigation = VideoBrowsingPageActions(
        onBack = back,
        onOpenRelated = { item, force ->
            browsing.open(item, force).also { if (it) latestPage.pauseAll(allowResume = false) }
        },
        hasPreviousVideo = browsing.isReturningToPlayer,
        isCellular = host.isCellular,
        onRemoveVisit = { key -> browsing.removeVisit(key) },
        playRelatedTransition = { item, bounds, radius, fromPlaybackEnd ->
            val from = browsing.currentKey
            val anchor = if (activity != null && from != null && bounds != null) {
                captureVideoReturnAnchor(activity, from, bounds, detailList)
            } else null
            browsing.openRelatedWithTransition(item, anchor, fromPlaybackEnd, makePort({ bounds }, { radius }))
        },
    )
    val onStackSelect: (VideoItem, Rect?, () -> Unit) -> Unit = { item, bounds, dismiss ->
        browsing.selectFromStack(item, makePort({ bounds }, { stackRadiusPx }), dismiss)
    }
    return navigation to onStackSelect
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
    val commentThreadOverlayHost = remember { CommentThreadOverlayHost() }
    BindVideoDetailBackHandler(
        enabled = !chrome.fullscreen && !chrome.portrait && !stackVisible && !chrome.multiWindowMode && !theaterMode,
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
                hideDetailChrome = hideDetailChrome, pipMode = chrome.pipMode,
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
    topOverlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
    body: @Composable () -> Unit,
) {
    val latestBody by rememberUpdatedState(body)
    val sharedBody = remember { androidx.compose.runtime.movableContentOf { latestBody() } }
    if (LocalPortraitMode.current?.active == true && !pipMode) {
        PortraitFeedStage(sharedBody)
        return
    }
    Box(Modifier.fillMaxSize()) {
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
            captureContentBackdrop = false,
        ) {
            sharedBody()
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
