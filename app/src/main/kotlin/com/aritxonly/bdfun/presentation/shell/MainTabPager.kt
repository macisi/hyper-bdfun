package com.aritxonly.bdfun

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.aritxonly.bdfun.core.model.home.HomeChannel
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.feature.home.presentation.HomeLargeCardAutoPlay
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.presentation.common.PageClickSpec
import com.aritxonly.bdfun.ui.DynamicFeedScrollRegistry
import com.aritxonly.bdfun.ui.FeedScreen
import com.aritxonly.bdfun.ui.HomeTopBarHeight
import com.aritxonly.bdfun.ui.MineScreen
import com.aritxonly.bdfun.ui.rememberDynamicFeedScrollRegistry

@androidx.compose.runtime.Stable
internal data class HomeTabPagerBindings(
    val channel: HomeChannel = HomeChannel.Recommend,
    val interactive: Boolean = true,
    val onChannelChange: (HomeChannel) -> Unit = {},
    val onPositionChange: (Float) -> Unit = {},
)

@androidx.compose.runtime.Stable
internal data class MainTabSwipeBindings(
    val enabled: Boolean = false,
    val onSwiped: (Int) -> Unit = {},
)

@androidx.compose.runtime.Stable
internal data class DynamicTabPagerBindings(
    val tab: String = "all",
    /** 顶部分段点击计数：点当前项也要能退出 UP 模式。 */
    val clickTick: Int = 0,
    val searchVisible: Boolean = false,
    val onTabChange: (String) -> Unit = {},
    val onPositionChange: (Float) -> Unit = {},
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MainTabPager(
    pager: MainTabMotion,
    channels: HomeChannelRegistry,
    session: UserProfile?,
    settings: SettingsBindings,
    dynamicRefreshTick: Int,
    mineList: androidx.compose.foundation.lazy.LazyListState,
    home: HomeTabPagerBindings = HomeTabPagerBindings(),
    swipe: MainTabSwipeBindings = MainTabSwipeBindings(),
    dynamic: DynamicTabPagerBindings = DynamicTabPagerBindings(),
    dynamicScrolls: DynamicFeedScrollRegistry = rememberDynamicFeedScrollRegistry(),
    /** UP 页一镜到底进度：主壳顶部动态分段和页面内容共用同一条时间线。 */
    onDynamicUpProgress: (Float) -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val homeAutoPlay = remember(
        settings.homeLargeAutoPlay,
        settings.homeLargeAutoPlayMuted,
        settings.homeLargeAutoPlayQuality,
    ) {
        HomeLargeCardAutoPlay(
            enabled = settings.homeLargeAutoPlay,
            muted = settings.homeLargeAutoPlayMuted,
            quality = settings.homeLargeAutoPlayQuality,
            onToggleMuted = { settings.homeLargeAutoPlayMuted = !settings.homeLargeAutoPlayMuted },
        )
    }
    val topBarHeight = HomeTopBarHeight
    var retainedPages by remember(pager) { mutableIntStateOf(0) }
    LaunchedEffect(pager) {
        // 先让当前页出首帧，再保留三个底栏页面，避免切换第一帧同时新建两棵页面树。
        withFrameNanos { }
        withFrameNanos { }
        retainedPages = 1
        withFrameNanos { }
        withFrameNanos { }
        retainedPages = pager.pageCount - 1
    }
    MainTabLayers(
        pager = pager,
        retained = retainedPages,
        swipeEnabled = swipe.enabled,
        onSwipePageChanged = swipe.onSwiped,
    ) { page ->
        when (page) {
            0 -> key(settings.homeChannels, settings.homeChannelOrder) {
                HomeSectionPager(
                    homeChannel = home.channel,
                    onChannelChange = home.onChannelChange,
                    onChannelPositionChange = home.onPositionChange,
                    registry = channels,
                    session = session,
                    settings = settings,
                    topBarHeight = topBarHeight,
                    interactive = home.interactive && pager.settledPage == 0,
                    pagerScrollEnabled = !swipe.enabled,
                    context = context,
                    homeAutoPlay = homeAutoPlay,
                )
            }

            1 -> MainFeedTab(
                session = session,
                dynamicRefreshTick = dynamicRefreshTick,
                dynamic = dynamic,
                scrollRegistry = dynamicScrolls,
                onDynamicUpProgress = { if (pager.currentPage == 1) onDynamicUpProgress(it) },
                visibleInShell = pager.settledPage == 1 && !dynamic.searchVisible,
                pagerScrollEnabled = !swipe.enabled,
            )

            else -> MainMineTab(session, settings, mineList, visibleInShell = pager.settledPage == 2)
        }
    }
}

/**
 * 首页多频道分页：推荐 / 直播 / 热门 / 番剧 / 影视。
 *
 * 顶部胶囊点选与手指左右横滑共用同一个 pager 状态，通过 [HomeChannelRegistry] 类型化分发。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HomeSectionPager(
    homeChannel: HomeChannel,
    onChannelChange: (HomeChannel) -> Unit,
    onChannelPositionChange: (Float) -> Unit,
    registry: HomeChannelRegistry,
    session: UserProfile?,
    settings: SettingsBindings,
    topBarHeight: androidx.compose.ui.unit.Dp,
    interactive: Boolean,
    pagerScrollEnabled: Boolean,
    context: android.content.Context,
    homeAutoPlay: HomeLargeCardAutoPlay,
) {
    val orderedChannels = remember(registry, settings.homeChannels, settings.homeChannelOrder) {
        registry.ordered(settings.homeChannels, settings.homeChannelOrder)
    }
    val latestChannel by rememberUpdatedState(homeChannel)
    val latestOnChannelChange by rememberUpdatedState(onChannelChange)
    val latestOnPositionChange by rememberUpdatedState(onChannelPositionChange)
    val sectionPager = rememberPagerState(
        initialPage = orderedChannels.indexOf(homeChannel).coerceAtLeast(0),
        pageCount = { orderedChannels.size },
    )
    // 顶栏点选触发的滚动期间，不要把手滑经过的中间页当成用户选择同步回去。
    var programmatic by remember { mutableStateOf(false) }
    LaunchedEffect(homeChannel) {
        val target = orderedChannels.indexOf(homeChannel).coerceAtLeast(0)
        if (sectionPager.settledPage != target ||
            (!sectionPager.isScrollInProgress && sectionPager.currentPageOffsetFraction != 0f)
        ) {
            programmatic = true
            try {
                sectionPager.animateScrollToPage(target, animationSpec = PageClickSpec)
            } finally {
                programmatic = false
            }
        }
    }
    LaunchedEffect(sectionPager) {
        snapshotFlow { sectionPager.settledPage }.collect { page ->
            val channel = orderedChannels[page]
            if (!programmatic && channel != latestChannel) latestOnChannelChange(channel)
        }
    }
    LaunchedEffect(sectionPager) {
        snapshotFlow {
            (sectionPager.currentPage + sectionPager.currentPageOffsetFraction)
                .coerceIn(0f, orderedChannels.lastIndex.toFloat())
        }.collect { latestOnPositionChange(it) }
    }
    WarmHomeNeighbors(sectionPager, orderedChannels, registry, interactive)
    val neighbors = homeNeighborCount(sectionPager, orderedChannels, registry, interactive)
    HorizontalPager(
        state = sectionPager,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = neighbors,
        userScrollEnabled = pagerScrollEnabled,
        overscrollEffect = null,
    ) { page ->
        val channel = orderedChannels[page]
        val active = interactive && sectionPager.settledPage == page
        registry[channel].render(
            HomeChannelRenderContext(
                session = session,
                settings = settings,
                topBarHeight = topBarHeight,
                interactive = active,
                autoPlay = homeAutoPlay,
                onOpenVideo = { navigateToVideo(context, it) },
            ),
        )
    }
}

/** 推荐首屏先独占布局，横滑或点选时让 Pager 立即准备目标页。 */
@Composable
private fun homeNeighborCount(
    pager: PagerState,
    channels: List<HomeChannel>,
    registry: HomeChannelRegistry,
    interactive: Boolean,
): Int {
    if (LocalConfiguration.current.screenWidthDp < 600 ||
        channels.getOrNull(pager.settledPage) != HomeChannel.Recommend
    ) return 1
    val recommend = registry[HomeChannel.Recommend]
    val ready by produceState(false, recommend, pager, interactive) {
        if (!interactive || value) return@produceState
        while (!value) {
            snapshotFlow {
                recommend.isIdleForNeighborWarmup() && recommend.hasFirstScreenContent()
            }.first { it }
            withFrameNanos { }
            awaitHomeIdle()
            value = recommend.isIdleForNeighborWarmup()
        }
    }
    return if (ready || pager.isScrollInProgress || pager.targetPage != pager.settledPage) 1 else 0
}

private suspend fun awaitHomeIdle() = suspendCancellableCoroutine { continuation ->
    val queue = android.os.Looper.myQueue()
    val handler = android.os.MessageQueue.IdleHandler {
        continuation.resume(Unit)
        false
    }
    queue.addIdleHandler(handler)
    continuation.invokeOnCancellation { queue.removeIdleHandler(handler) }
}

@Composable
private fun MainFeedTab(
    session: UserProfile?,
    dynamicRefreshTick: Int,
    dynamic: DynamicTabPagerBindings,
    scrollRegistry: DynamicFeedScrollRegistry,
    onDynamicUpProgress: (Float) -> Unit,
    visibleInShell: Boolean,
    pagerScrollEnabled: Boolean,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val loggedIn = AppGraph.loginStatus.isLoggedIn()
    val restoreFailed = loggedIn && AppGraph.session.restoreFailed
    val sessionLoading = loggedIn && (AppGraph.session.refreshing || (!AppGraph.session.resolved && !restoreFailed))
    FeedScreen(
        loggedIn = session != null,
        onNeedLogin = { navigateToLogin(context) },
        onOpenVideo = { navigateToVideo(context, it) },
        onOpenFeed = { navigateToFeed(context, it) },
        refreshTick = dynamicRefreshTick,
        tabsBinding = com.aritxonly.bdfun.ui.FeedPagerTabBindings(
            initialTab = dynamic.tab,
            clickTick = dynamic.clickTick,
            onTabChange = dynamic.onTabChange,
            onTabPositionChange = dynamic.onPositionChange,
            pagerScrollEnabled = pagerScrollEnabled,
        ),
        scrollRegistry = scrollRegistry,
        onUpProgress = onDynamicUpProgress,
        sessionPending = com.aritxonly.bdfun.ui.SessionPendingBindings(
            loading = sessionLoading,
            restoreFailed = restoreFailed,
            onRetry = { scope.launch { AppGraph.refreshSession() } },
        ),
        visibleInShell = visibleInShell,
    )
}

@Composable
private fun MainMineTab(
    session: UserProfile?,
    settings: SettingsBindings,
    mineList: androidx.compose.foundation.lazy.LazyListState,
    visibleInShell: Boolean,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val restoreFailed = AppGraph.session.restoreFailed
    val sessionLoading = AppGraph.session.refreshing || (!AppGraph.session.resolved && !restoreFailed)
    MineScreen(
        com.aritxonly.bdfun.ui.MineScreenRequest(
            profile = session,
            showSentHistory = settings.sentHistoryEntry,
            sessionRevision = AppGraph.session.identity.revision,
            sessionLoading = sessionLoading,
            loggedIn = AppGraph.loginStatus.isLoggedIn(),
            sessionRestoreFailed = restoreFailed,
            visibleInShell = visibleInShell,
        ),
        com.aritxonly.bdfun.ui.MineNavigation(
            { navigateToLogin(context) }, { navigateToSettings(context) },
            { navigateToLibrary(context) }, { navigateToHistory(context) },
            { navigateToWatchLater(context) }, { navigateToCache(context) },
            { navigateToMySent(context) }, { navigateToSpace(context, it) },
            { mid, fans -> RelationActivity.open(context, mid, fans) }, { navigateToVideo(context, it) },
            { initialTab -> navigateToPgcFollow(context, initialTab) },
            { scope.launch { AppGraph.refreshSession() } },
        ),
        AppGraph.mineDependencies,
        mineList,
    )
}
