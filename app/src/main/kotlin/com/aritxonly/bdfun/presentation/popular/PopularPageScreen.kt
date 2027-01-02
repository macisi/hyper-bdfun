package com.aritxonly.bdfun.presentation.popular

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.BindLazyScrollLimitFeedback
import com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh
import com.aritxonly.bdfun.feature.home.presentation.NativeRefreshToTopEffect
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.presentation.common.discover.DiscoverErrorState
import com.aritxonly.bdfun.ui.HomeTopBarHeight
import com.aritxonly.bdfun.ui.LocalContentSwitch
import com.aritxonly.bdfun.ui.LocalVideoCardMorphMenu
import com.aritxonly.bdfun.ui.contentSwitchItem
import com.aritxonly.bdfun.ui.openVideoReport
import com.aritxonly.bdfun.ui.rememberContentSwitch
import com.aritxonly.bdfun.ui.rememberStatusBarTop
import com.aritxonly.bdfun.ui.rememberVideoCardMorphMenuHandler
import com.aritxonly.bdfun.ui.saveVideoCover
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.bdfun.ui.stableVideoKeys
import com.aritxonly.teakui.navigation.TeakMorphMenuItem
import com.aritxonly.teakui.navigation.TeakMorphMenuItemStyle
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Blocklist
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.icon.symbol.Report
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * 首页第二段「热门」。
 *
 * 采用 HyperOS 4 1A 卡片、播放量/热门理由左图右文横卡与宽屏双列排布，支持「综合热门 / 全站排行榜」切换。
 */
@Composable
internal fun PopularPage(
    state: PopularPageStateHolder,
    topBarHeight: Dp = HomeTopBarHeight,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val morphMenu = rememberVideoCardMorphMenuHandler(rememberPopularVideoMorphItems(state))
    val statusBarTop = rememberStatusBarTop()
    val videos = state.videos
    val activeTab = state.activeTab
    val videoKeys = remember(videos, activeTab) { stableVideoKeys(videos, "popular-${activeTab.key}-") }
    val contentSwitch = rememberContentSwitch(activeTab.key, state.contentDirection)
    PopularPageEffects(state, gridState)

    CompositionLocalProvider(
        LocalContentSwitch provides contentSwitch,
        LocalVideoCardMorphMenu provides morphMenu,
    ) {
        AppPullToRefresh(
            isRefreshing = state.refreshing,
            onRefresh = { scope.launch { state.refresh() } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusBarTop + topBarHeight),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columnCount = remember(maxWidth) { resolvePopularGridColumnCount(maxWidth.value) }
                BindLazyScrollLimitFeedback(gridState, isVertical = true)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columnCount),
                    state = gridState,
                    modifier = Modifier.fillMaxSize().overScrollVertical(),
                    overscrollEffect = null,
                    contentPadding = PaddingValues(
                        start = PopularGridHorizontalPadding,
                        end = PopularGridHorizontalPadding,
                        top = statusBarTop + topBarHeight + 10.dp,
                        bottom = 104.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (columnCount > 1) 10.dp else 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    popularGridItems(state, scope, context, columnCount, videos, activeTab, videoKeys)
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.popularGridItems(
    state: PopularPageStateHolder,
    scope: kotlinx.coroutines.CoroutineScope,
    context: android.content.Context,
    columnCount: Int,
    videos: List<VideoItem>,
    activeTab: PopularTab,
    videoKeys: List<String>,
) {
    // 必须使用与 videoKeys 同一次组合快照捕获的 videos，避免 state.videos 先于外层重组变化导致下标越界。
    val resolvedKeys = if (videoKeys.size == videos.size) {
        videoKeys
    } else {
        stableVideoKeys(videos, "popular-${activeTab.key}-")
    }
    val loading = state.loading
    val error = state.error
    val loadedOnce = state.loadedOnce
    item(key = "popular-mode-chips", span = { GridItemSpan(maxLineSpan) }, contentType = "popular_mode_chips") {
        PopularModeChips(state, scope, PopularGridHorizontalPadding)
    }
    if (loading && videos.isEmpty()) {
        item(key = "popular-skeleton", span = { GridItemSpan(maxLineSpan) }, contentType = "popular_skeleton") {
            PopularSkeletonGrid(columnCount)
        }
    }
    error?.let { message ->
        if (videos.isEmpty()) {
            item(key = "popular-error", span = { GridItemSpan(maxLineSpan) }, contentType = "popular_error") {
                DiscoverErrorState(message) { scope.launch { state.retry() } }
            }
        }
    }
    itemsIndexed(items = videos, key = { index, _ -> resolvedKeys[index] }, contentType = { _, _ -> "popular_card" }) { _, video ->
        PopularVideoCard(
            video = video,
            columnCount = columnCount,
            rank = state.rankOf(video.bvid),
            onOpenVideo = { navigateToVideo(context, video) },
            modifier = Modifier.contentSwitchItem(),
        )
    }
    if (loadedOnce && !loading && videos.isEmpty() && error == null) {
        item(key = "popular-empty", span = { GridItemSpan(maxLineSpan) }, contentType = "popular_empty") {
            DiscoverErrorState("暂时没有热门内容") { scope.launch { state.retry() } }
        }
    }
    if (videos.isNotEmpty()) {
        item(key = "popular-footer", span = { GridItemSpan(maxLineSpan) }, contentType = "popular_footer") {
            PopularFeedFooter(state) { scope.launch { state.retry() } }
        }
    }
}

@Composable
private fun PopularPageEffects(state: PopularPageStateHolder, gridState: LazyGridState) {
    LaunchedEffect(state) { state.ensureLoaded() }
    var lastScrollToTop by remember(state) { mutableIntStateOf(state.scrollToTopRevision) }
    LaunchedEffect(state.scrollToTopRevision, gridState) {
        if (state.scrollToTopRevision == lastScrollToTop) return@LaunchedEffect
        lastScrollToTop = state.scrollToTopRevision
        if (gridState.layoutInfo.totalItemsCount > 0) gridState.scrollToItem(0)
    }
    NativeRefreshToTopEffect(
        request = state.refreshRequest,
        isBusy = { state.refreshing || state.loading },
        scrollToTop = { gridState.animateScrollToItem(0) },
        refresh = { state.refresh() },
    )
    // 使用 layoutInfo.totalItemsCount（包含顶部分类胶囊）判断触底，避免与视频数量混淆。
    val canLoadMore by rememberUpdatedState(
        state.activeTab == PopularTab.Comprehensive &&
            state.videos.isNotEmpty() &&
            !state.end &&
            !state.loadingMore &&
            !state.loading &&
            !state.refreshing &&
            state.error == null,
    )
    LaunchedEffect(state, gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .drop(1)
            .collect { (last, total) ->
                if (canLoadMore && total > 0 && last >= total - 4) state.loadMore()
            }
    }
}

/** 「热门」卡片形变菜单：复用推荐页紧凑图标排版，并补齐「不感兴趣（本次移除）」。 */
@Composable
private fun rememberPopularVideoMorphItems(
    state: PopularPageStateHolder,
): (VideoItem) -> List<TeakMorphMenuItem> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope, state) {
        { video ->
            val date = popularPublishDate(video.pubdate)
            val header = if (date.isNotBlank()) "${video.bvid} · $date" else video.bvid
            listOf(
                TeakMorphMenuItem(
                    text = header,
                    icon = MiuixIcons.Symbol.Copy,
                    style = TeakMorphMenuItemStyle.Header,
                ) {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("BV 号", video.bvid))
                    context.showToast("已复制 BV 号")
                },
                TeakMorphMenuItem(text = "添加至稍后再看", icon = MiuixIcons.Symbol.Playlist, dividerBefore = true) {
                    scope.launch {
                        val result = AppGraph.videoActions.watchLater(video.aid)
                        context.showToast(if (result is Outcome.Failure) "添加失败，请稍后重试" else "已添加至稍后再看")
                    }
                },
                TeakMorphMenuItem(text = "保存封面", enabled = video.cover.isNotBlank(), icon = MiuixIcons.Symbol.Image) {
                    saveVideoCover(context, scope, video.cover)
                },
                TeakMorphMenuItem(text = "不感兴趣", icon = MiuixIcons.Symbol.Hide, dividerBefore = true) {
                    state.dismiss(video)
                    context.showToast("已从当前列表移除")
                },
                TeakMorphMenuItem(
                    text = "拉黑 ${video.ownerName}",
                    enabled = video.ownerMid > 0L,
                    danger = true,
                    icon = MiuixIcons.Symbol.Blocklist,
                    dividerBefore = true,
                ) {
                    scope.launch {
                        val result = AppGraph.blockUser(video.ownerMid)
                        context.showToast(if (result is Outcome.Failure) "拉黑失败，请稍后重试" else "已拉黑 ${video.ownerName}")
                    }
                },
                TeakMorphMenuItem(text = "举报", enabled = video.aid > 0L, danger = true, icon = MiuixIcons.Symbol.Report) {
                    openVideoReport(context, video.aid)
                },
            )
        }
    }
}

private fun popularPublishDate(seconds: Long): String {
    if (seconds <= 0L) return ""
    return runCatching {
        java.time.Instant.ofEpochSecond(seconds)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .toString()
    }.getOrDefault("")
}
