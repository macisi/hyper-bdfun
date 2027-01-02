package com.aritxonly.bdfun

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.core.domain.HomeChannelPolicy
import com.aritxonly.bdfun.core.model.home.HomeChannel
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.home.presentation.HomeFeedState
import com.aritxonly.bdfun.feature.home.presentation.HomeLargeCardAutoPlay
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.presentation.live.LivePage
import com.aritxonly.bdfun.presentation.live.LivePageStateHolder
import com.aritxonly.bdfun.presentation.pgc.BangumiPage
import com.aritxonly.bdfun.presentation.pgc.BangumiPageStateHolder
import com.aritxonly.bdfun.presentation.pgc.CinemaPage
import com.aritxonly.bdfun.presentation.popular.PopularPage
import com.aritxonly.bdfun.presentation.popular.PopularPageStateHolder
import com.aritxonly.bdfun.ui.LivePulseHost
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState

/** 首页各频道渲染入口共享的宿主上下文，避免各调用点回查 AppGraph。 */
@Immutable
internal data class HomeChannelRenderContext(
    val session: UserProfile?,
    val settings: SettingsBindings,
    val topBarHeight: Dp,
    val interactive: Boolean,
    val autoPlay: HomeLargeCardAutoPlay,
    val onOpenVideo: (VideoItem) -> Unit,
)

/**
 * 单个首页频道在主壳中的全部绑定：回顶键、列表滚动器、顶栏材质进度、忙碌判定、
 * 预热/加载、重选刷新与内容渲染。
 */
@Stable
internal data class HomeChannelSlot(
    val channel: HomeChannel,
    val scrollTopKey: String,
    val scrollState: LazyGridState,
    val chrome: TeakPageScrollState,
    val isBusy: () -> Boolean,
    val isIdleForNeighborWarmup: () -> Boolean = { !isBusy() },
    val hasFirstScreenContent: () -> Boolean = { true },
    val ensureLoaded: suspend () -> Unit,
    val requestRefresh: () -> Unit,
    val render: @Composable (HomeChannelRenderContext) -> Unit = {},
) {
    suspend fun warm() = ensureLoaded()
}

/**
 * 首页频道类型化注册表：以 [HomeChannel] 唯一收口所有频道分发，
 * 构造时校验覆盖全部枚举值且不重复，消除主壳各层的数字下标与 `when` 散落分支。
 */
@Stable
internal class HomeChannelRegistry(slots: List<HomeChannelSlot>) {
    private val byChannel: Map<HomeChannel, HomeChannelSlot> = slots.associateBy { it.channel }

    init {
        require(byChannel.size == slots.size) { "首页频道槽位存在重复定义" }
        val missing = HomeChannel.entries.filterNot { it in byChannel }
        require(missing.isEmpty()) { "首页频道槽位缺失: $missing" }
    }

    /** 按 [HomeChannel.entries] 固定顺序排列的全部槽位，便于稳定组合绑定。 */
    val all: List<HomeChannelSlot> = HomeChannel.entries.map { byChannel.getValue(it) }

    operator fun get(channel: HomeChannel): HomeChannelSlot = byChannel.getValue(channel)

    fun ordered(keys: Set<String>, order: List<String> = HomeChannelPolicy.defaultOrder): List<HomeChannel> =
        HomeChannelPolicy.ordered(keys, order)

    fun orderedSlots(
        keys: Set<String>,
        order: List<String> = HomeChannelPolicy.defaultOrder,
    ): List<HomeChannelSlot> = ordered(keys, order).map { get(it) }

    fun selected(
        current: HomeChannel,
        keys: Set<String>,
        order: List<String> = HomeChannelPolicy.defaultOrder,
    ): HomeChannel = HomeChannelPolicy.selected(current, keys, order)

    fun isBusy(channel: HomeChannel): Boolean = get(channel).isBusy()

    fun requestRefresh(channel: HomeChannel) = get(channel).requestRefresh()

    suspend fun warm(channel: HomeChannel) = get(channel).warm()
}

@Composable
internal fun rememberHomeChannelRegistry(homeFeed: HomeFeedState): HomeChannelRegistry {
    val homeChrome = rememberTeakPageScrollState()
    val liveChrome = rememberTeakPageScrollState()
    val popularChrome = rememberTeakPageScrollState()
    val bangumiChrome = rememberTeakPageScrollState()
    val cinemaChrome = rememberTeakPageScrollState()
    val homeGrid = rememberLazyGridState()
    val liveGrid = rememberLazyGridState()
    val popularGrid = rememberLazyGridState()
    val bangumiGrid = rememberLazyGridState()
    val cinemaGrid = rememberLazyGridState()
    val liveState = AppGraph.livePageState
    val popularState = AppGraph.popularPageState
    val bangumiState = AppGraph.bangumiPageState
    val cinemaState = AppGraph.cinemaPageState
    return remember(
        homeFeed, liveState, popularState, bangumiState, cinemaState,
        homeChrome, liveChrome, popularChrome, bangumiChrome, cinemaChrome,
        homeGrid, liveGrid, popularGrid, bangumiGrid, cinemaGrid,
    ) {
        HomeChannelRegistry(
            listOf(
                recommendChannelSlot(homeFeed, homeGrid, homeChrome),
                liveChannelSlot(liveState, liveGrid, liveChrome),
                popularChannelSlot(popularState, popularGrid, popularChrome),
                bangumiChannelSlot(bangumiState, bangumiGrid, bangumiChrome),
                cinemaChannelSlot(cinemaState, cinemaGrid, cinemaChrome),
            ),
        )
    }
}

private fun recommendChannelSlot(
    home: HomeFeedState,
    gridState: LazyGridState,
    chrome: TeakPageScrollState,
) = HomeChannelSlot(
    channel = HomeChannel.Recommend,
    scrollTopKey = "home",
    scrollState = gridState,
    chrome = chrome,
    isBusy = { gridState.isScrollInProgress || home.loading || home.refreshing || home.loadingMore },
    isIdleForNeighborWarmup = { !gridState.isScrollInProgress && !home.refreshing && !home.loadingMore },
    hasFirstScreenContent = {
        gridState.layoutInfo.visibleItemsInfo.isNotEmpty() || (!home.loading && home.videos.isEmpty())
    },
    ensureLoaded = {
        home.ensureLoaded {
            gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
        }
    },
    requestRefresh = { home.requestRefresh() },
    render = { ctx ->
        HomeScreenRoute(
            state = home,
            gridState = gridState,
            onOpenVideo = ctx.onOpenVideo,
            cardStyle = ctx.settings.homeCardStyle,
            interactive = ctx.interactive,
            topBarHeight = ctx.topBarHeight,
            autoPlay = ctx.autoPlay,
        )
    },
)

private fun liveChannelSlot(
    state: LivePageStateHolder,
    gridState: LazyGridState,
    chrome: TeakPageScrollState,
) = HomeChannelSlot(
    channel = HomeChannel.Live,
    scrollTopKey = "live",
    scrollState = gridState,
    chrome = chrome,
    isBusy = { gridState.isScrollInProgress || state.loading || state.refreshing },
    ensureLoaded = { state.ensureLoaded() },
    requestRefresh = { state.requestRefresh() },
    render = { ctx ->
        LivePulseHost(ctx.interactive) {
            LivePage(
                state = state,
                loggedIn = ctx.session != null,
                topBarHeight = ctx.topBarHeight,
                gridState = gridState,
            )
        }
    },
)

private fun popularChannelSlot(
    state: PopularPageStateHolder,
    gridState: LazyGridState,
    chrome: TeakPageScrollState,
) = HomeChannelSlot(
    channel = HomeChannel.Popular,
    scrollTopKey = "popular",
    scrollState = gridState,
    chrome = chrome,
    isBusy = { gridState.isScrollInProgress || state.loading || state.refreshing },
    ensureLoaded = { state.ensureLoaded() },
    requestRefresh = { state.requestRefresh() },
    render = { ctx ->
        PopularPage(state = state, topBarHeight = ctx.topBarHeight, gridState = gridState)
    },
)

private fun bangumiChannelSlot(
    state: BangumiPageStateHolder,
    gridState: LazyGridState,
    chrome: TeakPageScrollState,
) = HomeChannelSlot(
    channel = HomeChannel.Bangumi,
    scrollTopKey = "pgc",
    scrollState = gridState,
    chrome = chrome,
    isBusy = { gridState.isScrollInProgress || state.loading || state.refreshing },
    ensureLoaded = { state.ensureLoaded() },
    requestRefresh = { state.requestRefresh() },
    render = { ctx ->
        BangumiPage(state = state, topBarHeight = ctx.topBarHeight, gridState = gridState)
    },
)

private fun cinemaChannelSlot(
    state: BangumiPageStateHolder,
    gridState: LazyGridState,
    chrome: TeakPageScrollState,
) = HomeChannelSlot(
    channel = HomeChannel.Cinema,
    scrollTopKey = "cinema",
    scrollState = gridState,
    chrome = chrome,
    isBusy = { gridState.isScrollInProgress || state.loading || state.refreshing },
    ensureLoaded = { state.ensureLoaded() },
    requestRefresh = { state.requestRefresh() },
    render = { ctx ->
        CinemaPage(state = state, topBarHeight = ctx.topBarHeight, gridState = gridState)
    },
)
