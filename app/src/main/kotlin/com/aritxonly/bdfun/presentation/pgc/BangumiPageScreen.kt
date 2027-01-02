package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.model.pgc.PgcRankChannel
import com.aritxonly.bdfun.design.BindLazyScrollLimitFeedback
import com.aritxonly.bdfun.feature.pgc.application.BangumiRankSection
import com.aritxonly.bdfun.feature.pgc.application.BangumiRankStateHolder
import com.aritxonly.bdfun.ui.HomeTopBarHeight
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

internal fun resolvePgcGridColumnCount(maxWidthDp: Float): Int = when {
    maxWidthDp < 600f -> 3
    maxWidthDp < 840f -> 4
    else -> 6
}

/**
 * 首页第三段「番剧」/ 第五段「影视」共用的页面实现。
 *
 * 外壳与推荐页一致（顶栏渐进模糊和原生下拉刷新），
 * 内容为扇形头图 + 最近追番/追剧 + 热门排行榜（胶囊切榜）+ 推荐网格。
 */
@Composable
internal fun BangumiPage(
    state: BangumiPageStateHolder,
    rankState: BangumiRankStateHolder = AppGraph.bangumiRankState,
    followingSectionTitle: String = "最近追番",
    rankChannel: PgcRankChannel = PgcRankChannel.Bangumi,
    topBarHeight: Dp = HomeTopBarHeight,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statusBarTop = com.aritxonly.bdfun.ui.rememberStatusBarTop()
    val rankUi by rankState.state.collectAsStateWithLifecycle()
    LaunchedEffect(rankState) { rankState.ensureLoaded() }
    val bannerItems = remember(rankUi.sections, state.cards, state.timeline) {
        bangumiBannerItems(state, rankUi.sections)
    }
    LaunchedEffect(state.timeline) { state.ensureTimelineIntros() }
    BangumiPageEffects(state, gridState)
    BindLazyScrollLimitFeedback(gridState, isVertical = true)

    val sidePadding = 10.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columnCount = resolvePgcGridColumnCount(maxWidth.value)
        val columns = remember(columnCount) { GridCells.Fixed(columnCount) }

        com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
            isRefreshing = state.refreshing,
            onRefresh = { scope.launch { rankState.refresh() }; scope.launch { state.refresh() } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusBarTop + topBarHeight),
        ) {
            LazyVerticalGrid(
                columns = columns,
                state = gridState,
                modifier = Modifier.fillMaxSize().overScrollVertical(),
                overscrollEffect = null,
                contentPadding = PaddingValues(
                    start = sidePadding,
                    end = sidePadding,
                    top = topBarHeight + statusBarTop,
                    bottom = 104.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "pgc-banner", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_banner") {
                    BangumiBanner(bannerItems) { seasonId -> openBangumi(context, seasonId) }
                }
                bangumiFollowSection(state, context, sidePadding, followingSectionTitle, sidePadding)
                rankUi.error?.let { error ->
                    item(key = "pgc-rank-retry", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_rank_retry") {
                        com.aritxonly.bdfun.presentation.common.discover.DiscoverErrorState(error) {
                            scope.launch { rankState.refresh() }
                        }
                    }
                }
                bangumiHotRankModule(
                    rankUi = rankUi,
                    holder = rankState,
                    onOpenSeason = { seasonId -> openBangumi(context, seasonId) },
                    onOpenBoard = { section ->
                        section.tabs.firstOrNull()?.let { tab ->
                            com.aritxonly.bdfun.BangumiRankBoardActivity.open(
                                context = context,
                                tab = tab,
                                title = section.title,
                                channel = rankChannel,
                            )
                        }
                    },
                    sidePadding = sidePadding,
                    endPadding = sidePadding,
                )
                if (state.cards.isNotEmpty()) {
                    item(key = "pgc-recommend-title", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_recommend_title") {
                        PgcSectionHeader(title = "推荐", accent = MiuixTheme.colorScheme.primary)
                    }
                }
                items(state.cards, key = { it.seasonId }, contentType = { "pgc_card" }) { item ->
                    BangumiCardItem(item) { openBangumi(context, item.seasonId) }
                }
                bangumiPageStateItems(state, scope)
            }
        }
    }
}

/**
 * 首页第五段「影视」：完全复用 [BangumiPage]，只换数据源、榜单与追剧标题。
 * 不复制任何 UI 代码，布局/卡片/动效参数与番剧页保持一致。
 */
@Composable
internal fun CinemaPage(
    state: BangumiPageStateHolder,
    topBarHeight: Dp = HomeTopBarHeight,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    BangumiPage(
        state = state,
        rankState = AppGraph.cinemaRankState,
        followingSectionTitle = "最近追剧",
        rankChannel = PgcRankChannel.Cinema,
        topBarHeight = topBarHeight,
        gridState = gridState,
    )
}

private fun bangumiBannerItems(
    state: BangumiPageStateHolder,
    sections: List<BangumiRankSection>,
): List<BangumiBannerItem> {
    val fromTimeline = state.timeline.mapNotNull { card ->
        if (card.cover.isBlank()) null
        else BangumiBannerItem(card.cover, card.title, card.subtitle, card.seasonId)
    }
    val fromRank = sections.firstOrNull()?.entries.orEmpty().mapNotNull { entry ->
        val image = entry.banner.ifBlank { entry.cover }
        if (image.isBlank()) null
        else BangumiBannerItem(image, entry.title, entry.subtitle, entry.seasonId)
    }
    val fromCards = state.cards.map {
        BangumiBannerItem(it.cover, it.title, it.indexShow, it.seasonId)
    }
    return (fromTimeline + fromRank + fromCards).distinctBy { it.seasonId }.take(10)
}

@Composable
private fun BangumiPageEffects(state: BangumiPageStateHolder, gridState: LazyGridState) {
    LaunchedEffect(state) { state.ensureLoaded() }
    com.aritxonly.bdfun.feature.home.presentation.NativeRefreshToTopEffect(
        request = state.refreshRequest,
        isBusy = { state.refreshing || state.loading },
        scrollToTop = { gridState.animateScrollToItem(0) },
        refresh = { state.refresh() },
    )
    LaunchedEffect(state, gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .drop(1)
            .collect { (last, total) ->
                if (
                    state.cards.isNotEmpty() &&
                    !state.loading &&
                    !state.loadingMore &&
                    !state.refreshing &&
                    !state.end &&
                    state.loadMoreError == null &&
                    total > 0 &&
                    last >= total - 4
                ) {
                    state.loadMore()
                }
            }
    }
}

/** 构造番剧/影视详情页 Intent：供普通跳转与一镜到底转场共用。 */
internal fun bangumiIntent(context: android.content.Context, seasonId: Long, epId: Long = 0L): android.content.Intent {
    val snapshot = com.aritxonly.bdfun.core.model.video.VideoItem(
        bvid = "",
        aid = 0L,
        title = "",
        cover = "",
        ownerName = "",
        ownerFace = "",
        ownerMid = 0L,
        play = 0L,
        danmaku = 0L,
        duration = 0,
        pubdate = 0L,
    )
    return com.aritxonly.bdfun.navigation.createRouteIntent(
        context,
        com.aritxonly.bdfun.navigation.videoRoute(
            snapshot,
            seasonId = seasonId,
            epId = epId,
        ),
    )
}

/** 打开番剧/影视：带 season_id（可选 ep_id）进视频详情页。 */
internal fun openBangumi(context: android.content.Context, seasonId: Long, epId: Long = 0L) {
    if (seasonId <= 0L) return
    runCatching {
        context.startActivity(bangumiIntent(context, seasonId, epId))
    }.onFailure {
        android.widget.Toast.makeText(context, "无法打开番剧", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun rememberBangumiOpener(context: android.content.Context): (Long) -> Unit =
    remember(context) {
        { seasonId: Long -> openBangumi(context, seasonId) }
    }
