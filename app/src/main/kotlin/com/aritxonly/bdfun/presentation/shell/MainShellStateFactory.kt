package com.aritxonly.bdfun

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.aritxonly.bdfun.core.application.SessionIdentity
import com.aritxonly.bdfun.core.domain.DynamicFeedTab
import com.aritxonly.bdfun.core.domain.DynamicTabPolicy
import com.aritxonly.bdfun.core.domain.HomeChannelPolicy
import com.aritxonly.bdfun.core.model.home.HomeChannel
import com.aritxonly.bdfun.feature.feed.presentation.FeedState
import com.aritxonly.bdfun.ui.DynamicFeedScrollRegistry
import com.aritxonly.bdfun.ui.RegisterScrollTop
import com.aritxonly.bdfun.ui.UiSwapDurationMs
import com.aritxonly.bdfun.ui.rememberDynamicFeedScrollRegistry
import com.aritxonly.bdfun.ui.rememberManualProgress
import com.aritxonly.teakui.AdaptiveDockItem
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.chrome.isWideFoldTopBar
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

@Composable
internal fun rememberMainShellState(background: Color): MainShellState {
    val destinations = rememberMainDestinations()
    val tabPagerState = rememberSaveable(saver = MainTabMotion.saver(destinations.size)) {
        MainTabMotion(destinations.size)
    }
    val dynamicChrome = rememberTeakPageScrollState()
    val searchChrome = rememberTeakPageScrollState()
    val mineChrome = rememberTeakPageScrollState()
    val mineList = rememberLazyListState()
    // 登录态放在进程级单例，LoginActivity 登录成功后直接写，这里立即刷新。
    val session by AppGraph.session
    val ui = rememberMainShellUi(AppGraph.settings.homeChannels, AppGraph.settings.homeChannelOrder)
    val appScope = rememberCoroutineScope()
    val (topSearch, bottomSearch, bottomMotion) = rememberMainSearchSessions(appScope, searchChrome)
    // 搜索页渐变进度：和头像/消息那两个插槽的切换速率完全一致。
    val searchReveal = rememberManualProgress(if (topSearch.active) 1f else 0f, UiSwapDurationMs)

    val unreadMessageCount = rememberMainMessageBadge(AppGraph.session.identity)
    val dynamicEntered by remember(ui, destinations, tabPagerState) {
        derivedStateOf {
            ui.dynamicTabRequested && destinations[tabPagerState.settledPage].key == "dynamics"
        }
    }
    val unreadDynamicCount = if (AppGraph.settings.dynamicUpdateReminder) {
        rememberDynamicBadge(AppGraph.session.identity, dynamicEntered)
    } else 0

    BindMainSessionRefresh()
    // 视频页收起态点「回首页」或桌面快捷方式跳转：主壳在组合期内消费一次跨页请求。
    HandleMainTabShortcutRequests(ui, topSearch, bottomSearch, tabPagerState)
    // 首页数据放在 App 层：进视频/搜索/设置再返回时不会重新拉取，滚动位置也保留。
    val homeFeed = AppGraph.homeFeedState
    val channels = rememberHomeChannelRegistry(homeFeed)
    // 动态页每个分类独立状态；顶栏和滚动跟踪跟随当前分类。
    val dynamicFeed = rememberDynamicTabState(ui).feed
    val dynamicScrolls = rememberDynamicFeedScrollRegistry()
    val activeDynamicList = dynamicScrolls[ui.dynamicTab].activeListState(dynamicFeed)
    RegisterActiveScrollTop(tabPagerState, ui, channels, activeDynamicList)
    TrackMainShellPages(channels, activeDynamicList, mineList, dynamicChrome, mineChrome)

    val backdrop = rememberLayerBackdrop(backgroundColor = background)
    val searchBackdrop = rememberLayerBackdrop(onDrawUnderlay = { drawRect(background) })
    val tabItems = rememberMainTabItems(destinations, unreadDynamicCount)
    val windowSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current.density
    val wideNavigation = usesSplitWideNavigation(
        wideFoldTopBar = isWideFoldTopBar(),
        widthDp = windowSize.width / density,
        heightDp = windowSize.height / density,
    )
    val chrome = remember(dynamicChrome, searchChrome, mineChrome, mineList, dynamicScrolls) {
        MainShellChrome(dynamicChrome, searchChrome, mineChrome, mineList, dynamicScrolls)
    }
    val navigation = remember(tabPagerState, destinations, tabItems, appScope) {
        MainShellNavigation(tabPagerState, destinations, tabItems, appScope)
    }
    val feeds = remember(session, homeFeed, dynamicFeed, unreadMessageCount) {
        MainShellFeeds(session, homeFeed, dynamicFeed, unreadMessageCount)
    }
    val layers = remember(backdrop, searchBackdrop, wideNavigation) {
        MainShellBackdrops(backdrop, searchBackdrop, wideNavigation)
    }
    return remember(ui, navigation, chrome, channels, feeds, layers, searchReveal, topSearch, bottomSearch, bottomMotion) {
        MainShellState(
            ui, navigation, chrome, channels, feeds, layers, searchReveal,
            topSearch, bottomSearch, bottomMotion, { AppGraph.searchStateHolder() },
        )
    }
}

/** 仅在横屏或超宽窗口（≥840dp）下把底栏与搜索按钮拆到左右两端；平板竖屏保持居中收拢与顶部胶囊对称。 */
internal fun usesSplitWideNavigation(wideFoldTopBar: Boolean, widthDp: Float, heightDp: Float): Boolean =
    wideFoldTopBar && widthDp >= 600f && (widthDp >= heightDp || widthDp >= 840f)

@Composable
private fun rememberMainSearchSessions(
    appScope: kotlinx.coroutines.CoroutineScope,
    searchChrome: TeakPageScrollState,
): Triple<ShellSearchSession, ShellSearchSession, BottomSearchMotion> {
    val topSearch = remember(appScope, searchChrome) {
        ShellSearchSession(
            scope = appScope,
            resetChrome = { searchChrome.reset() },
            animationsEnabled = { AppGraph.settings.animationsEnabled },
        )
    }
    val bottomMotion = remember { BottomSearchMotion() }
    val bottomSearch = remember(appScope, searchChrome, bottomMotion, topSearch) {
        ShellSearchSession(
            scope = appScope,
            resetChrome = { searchChrome.reset() },
            animationsEnabled = { AppGraph.settings.animationsEnabled },
            motion = bottomMotion,
            onBeforeOpen = { topSearch.clearDraft() },
        )
    }
    return Triple(topSearch, bottomSearch, bottomMotion)
}

@Composable
private fun HandleMainTabShortcutRequests(
    ui: MainShellUiStateHolder,
    topSearch: ShellSearchSession,
    bottomSearch: ShellSearchSession,
    tabPagerState: MainTabMotion,
) {
    val requests = AppGraph.mainTabRequests
    LaunchedEffect(requests.pendingShortcut, requests.requestSeq) {
        when (requests.pendingShortcut) {
            MainTabShortcut.HOME -> {
                topSearch.close()
                bottomSearch.closeImmediately()
                ui.dynamicTabRequested = false
                ui.cancelTabTransition()
                tabPagerState.scrollToPage(0)
                ui.homeChannel = HomeChannel.Recommend
                requests.consumeShortcut()
            }
            MainTabShortcut.LIVE -> {
                topSearch.close()
                bottomSearch.closeImmediately()
                ui.dynamicTabRequested = false
                ui.cancelTabTransition()
                tabPagerState.scrollToPage(0)
                ui.homeChannel = HomeChannel.Live
                requests.consumeShortcut()
            }
            MainTabShortcut.SEARCH -> {
                bottomSearch.closeImmediately()
                ui.dynamicTabRequested = false
                ui.cancelTabTransition()
                tabPagerState.scrollToPage(0)
                topSearch.open(requestFocus = true)
                requests.consumeShortcut()
            }
            null -> Unit
        }
    }
}

@Composable
private fun RegisterActiveScrollTop(
    pager: MainTabMotion,
    ui: MainShellUiStateHolder,
    channels: HomeChannelRegistry,
    activeDynamicList: LazyStaggeredGridState,
) {
    when (pager.currentPage) {
        0 -> {
            val slot = channels[ui.homeChannel]
            RegisterScrollTop(slot.scrollState, slot.scrollTopKey)
        }
        1 -> RegisterScrollTop(activeDynamicList, "dynamic")
    }
}

@Composable
private fun BindMainSessionRefresh() {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        var firstStart = true
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (firstStart || !AppGraph.session.resolved) {
                firstStart = false
                AppGraph.refreshSession()
            }
        }
    }
}

@Composable
private fun rememberDynamicTabState(ui: MainShellUiStateHolder): DynamicTabState {
    val keys = AppGraph.settings.dynamicFeedTabs
    val order = AppGraph.settings.dynamicFeedTabOrder
    val tabs = remember(keys, order) { DynamicTabPolicy.ordered(keys, order) }
    val defaultTab = AppGraph.settings.dynamicDefaultTab
    LaunchedEffect(tabs) {
        if (ui.dynamicTab.isEmpty()) {
            ui.dynamicTab = DynamicTabPolicy.initialKey(keys, order, defaultTab)
        }
        if (tabs.isNotEmpty() && tabs.none { it.key == ui.dynamicTab }) {
            ui.dynamicTab = tabs.first().key
        }
    }
    return DynamicTabState(tabs, AppGraph.dynamicFeedStateFor(ui.dynamicTab))
}

internal class DynamicTabState(
    val tabs: List<DynamicFeedTab>,
    val feed: FeedState,
)

/** 首页各频道 / 动态 / 我的各自绑定滚动进度。 */
@Composable
private fun TrackMainShellPages(
    channels: HomeChannelRegistry,
    activeDynamicList: LazyStaggeredGridState,
    mineList: LazyListState,
    dynamic: TeakPageScrollState,
    mine: TeakPageScrollState,
) {
    channels.all.forEach { slot -> TrackTeakPageScroll(slot.scrollState, slot.chrome) }
    TrackTeakPageScroll(activeDynamicList, dynamic)
    TrackTeakPageScroll(mineList, mine)
}

@Composable
private fun rememberMainMessageBadge(identity: SessionIdentity): Int {
    val owner = identity.mid
    val messageBadge = remember(identity) { AppGraph.messageBadgeStateHolder(owner) }
    val messageBadgeState by messageBadge.state.collectAsStateWithLifecycle()
    val unreadMessageCount = messageBadgeState.unreadCount
    val unreadLifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(identity, unreadLifecycleOwner) {
        if (owner == null) return@LaunchedEffect
        unreadLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                messageBadge.refresh()
                kotlinx.coroutines.delay(60_000)
            }
        }
    }
    return unreadMessageCount
}

@Composable
private fun rememberMainShellUi(channels: Set<String>, order: List<String>): MainShellUiStateHolder {
    val ui = remember { MainShellUiStateHolder() }
    LaunchedEffect(channels, order) {
        ui.homeChannel = HomeChannelPolicy.selected(ui.homeChannel, channels, order)
    }
    return ui
}

@Composable
private fun rememberMainTabItems(destinations: List<Destination>, unreadDynamicCount: Int): List<AdaptiveDockItem> {
    return remember(destinations, unreadDynamicCount) {
        destinations.map { destination ->
            AdaptiveDockItem(
                key = destination.key,
                label = destination.label,
                icon = destination.icon,
                iconScale = if (destination.key == "home") 0.95f else 1f,
                badge = if (destination.key == "dynamics" && unreadDynamicCount > 0) {
                    if (unreadDynamicCount > 99) "99+" else unreadDynamicCount.toString()
                } else null,
            )
        }
    }
}
