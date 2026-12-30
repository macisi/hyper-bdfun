package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.feature.library.application.*
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.motion.TeakParticleBurstLayer
import com.aritxonly.teakui.motion.TeakParticleBurstState
import com.aritxonly.teakui.motion.TeakParticleRemovalSync
import com.aritxonly.teakui.motion.rememberTeakParticleBurstState
import com.aritxonly.teakui.navigation.TeakPagerTabs
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun LibraryModePage(content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions) {
    val gridState = rememberLazyGridState()
    RegisterScrollTop(gridState, "library")
    if (layout.isActive) TrackTeakPageScroll(gridState)
    val showOverview = layout.mode == 0 && content.detailFolderId == null &&
        content.favoriteTab == FavoriteViewTab.Folders
    val showSubscriptions = layout.mode == 0 && content.detailFolderId == null &&
        content.favoriteTab == FavoriteViewTab.Subscriptions
    LibraryModeEffects(gridState, layout, actions, enableLoadMore = !showOverview && !showSubscriptions)
    // 收藏/历史/稍后再看共用一份删除爆炸：删卡片时在卡片原位置炸一簇粒子，
    // 列表本身仍按原来的顺序瞬间重排（懒网格不重排就没有动画可言）。
    val particle = rememberTeakParticleBurstState()
    Box(modifier = Modifier.fillMaxSize()) {
        LibraryGrid(content, layout, actions, gridState, particle)
        TeakParticleBurstLayer(particle)
    }
}

@Composable
private fun LibraryGrid(content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    particle: TeakParticleBurstState,
) {
    val statusBarTop = com.aritxonly.bdfun.ui.rememberStatusBarTop()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 和热门页/搜索结果完全同一套：一列视频行，宽屏用有界网格；
        // 骨架、分页尾巴也直接复用那两份实现，不再单独维护一套卡片。
        val wide = maxWidth >= 600.dp
        LibraryGridBody(content, layout, actions, gridState, wide, statusBarTop, particle)
    }
}

/** 网格主体：标签状态、内容切换过渡和列表本身，拆出来是为了守住单函数行数门槛。 */
@Composable
private fun LibraryGridBody(
    content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState, wide: Boolean,
    statusBarTop: androidx.compose.ui.unit.Dp,
    particle: TeakParticleBurstState,
) {
    var historyCategory by rememberSaveable { mutableStateOf(HistoryCategory.All) }
    LaunchedEffect(actions.owner, historyCategory) { if (layout.mode == 1) actions.onHistoryCategory(historyCategory) }
    // 收藏视图/收藏夹详情/历史分类切换的滑动方向：内容从切换那一侧滑进来。
    val viewMemory = remember { ViewSwitchMemory() }
    val direction = viewMemory.direction(content.favoriteTab, content.detailFolderId, historyCategory, if (layout.mode == 0) 0 else content.folderIndex)
    val switchKey = librarySwitchKey(layout.mode, content, historyCategory)
    val switch = rememberContentSwitch(switchKey, direction)
    // 进入/退出收藏夹详情或切换「视频 / 收藏夹」时回到列表顶部，避免沿用上一视图的滚动位置。
    LaunchedEffect(content.detailFolderId, content.favoriteTab) { gridState.scrollToItem(0) }
    val selectCategory: (HistoryCategory) -> Unit = { category ->
        if (category != historyCategory) {
            actions.onHistoryCategory(category)
            historyCategory = category
            gridState.requestScrollToItem(0)
        }
    }
    val rows = rememberLibraryRows(content, layout.mode, historyCategory)
    // 稍后再看进视频时用完整列表建队列；历史记录过滤掉直播/专栏等不可连播条目。
    val queueRows = libraryQueueRows(layout.mode, content, rows, historyCategory)
    // 只对「用户手动删除」炸：切页签/收藏夹/历史分类是整页换内容，generation 一变只重置基线。
    val rowKeys = remember(rows) { rows.map { it.bvid } }
    val stableRowKeys = remember(rows, layout.mode) { stableVideoKeys(rows, "library-${layout.mode}-") }
    val historyEntryMap = remember(layout.mode, content.historyEntries, content.watchLaterEntries) {
        when (layout.mode) {
            1 -> content.historyEntries.associateBy { it.bvid to it.cid }
            2 -> content.watchLaterEntries.associateBy { it.bvid to it.cid }
            else -> emptyMap()
        }
    }
    // 用重新布局前的可见项筛选，排除预载及此前滚出屏幕的旧锚点。
    val visibleRemovals = remember(layout.removal?.seq, layout.mode) {
        val removal = layout.removal
        if (removal == null || removal.seq == 0 || !layout.isActive) emptySet() else {
            val prefix = "library-${layout.mode}-"
            gridState.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                val key = item.key as? String ?: return@mapNotNull null
                if (!key.startsWith(prefix)) return@mapNotNull null
                key.removePrefix(prefix).substringBeforeLast('#').takeIf { it in removal.keys }
            }.toSet()
        }
    }
    TeakParticleRemovalSync(
        state = particle,
        generation = switchKey,
        keys = rowKeys,
        expectedRemovals = visibleRemovals,
    )
    val showOverview = layout.mode == 0 && content.detailFolderId == null && content.favoriteTab == FavoriteViewTab.Folders
    val showSubscriptions = layout.mode == 0 && content.detailFolderId == null && content.favoriteTab == FavoriteViewTab.Subscriptions
    androidx.compose.runtime.CompositionLocalProvider(LocalContentSwitch provides switch, LocalDisableVideoRowFade provides (layout.mode == 0)) {
        // 组合期取好：LazyGrid 的 scope 不是 @Composable，不能在里面读 CompositionLocal。
        val switchItem = Modifier.contentSwitchItem(minAlpha = if (layout.mode == 0) 1f else 0f)
        LazyVerticalGrid(
            state = gridState,
            modifier = libraryTabSwipe(content, layout, historyCategory, selectCategory, actions.favorite.onSelectTab),
            columns = if (wide) BoundedVideoGridCells(280.dp, 420.dp) else GridCells.Fixed(1),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp,
                top = statusBarTop + TeakChromeDefaults.ContentTopPadding,
                bottom = if (content.batchMode) 92.dp else TeakChromeDefaults.ContentBottomPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            libraryGridHeader(content, layout, actions, historyCategory, selectCategory)
            when {
                showOverview -> libraryFavoriteOverviewItems(content, actions, switchItem)
                showSubscriptions -> libraryCollectedItems(content.favorite.collected, actions.favorite.collected,
                    actions.onOpenVideo, actions.onPrepareCollection, switchItem)
                else -> libraryModeGridItems(content, layout, actions, historyCategory, rows, queueRows, switchItem, particle,
                    stableRowKeys, historyEntryMap)
            }
        }
    }
}

/** 收藏页不把 folderIndex 放进 switchKey：切回「视频」时 tab 先变、folderIndex 晚一帧才变，避免双重闪烁。 */
private fun librarySwitchKey(mode: Int, content: LibraryModeContent, history: HistoryCategory) =
    if (mode == 0) listOf(0, content.favoriteTab, content.detailFolderId) else listOf(mode, history)

private fun libraryQueueRows(
    mode: Int,
    content: LibraryModeContent,
    rows: List<com.aritxonly.bdfun.core.model.video.VideoItem>,
    historyCategory: HistoryCategory,
) = when (mode) {
    2 -> if (content.allWatchLater.isNotEmpty()) content.allWatchLater else rows
    1 -> content.historyEntries
        .filter { (historyCategory == HistoryCategory.All || it.historyCategory() == historyCategory) && it.isVideoPlayable }
        .map { it.toVideoItem() }
    else -> rows
}

/** 记录上一次视图组合键，推导页内内容切换的滑入方向（+1 从左、-1 从右）。 */
private class ViewSwitchMemory {
    private var lastTab: FavoriteViewTab? = null
    private var lastDetail: Long? = null
    private var lastHistory: HistoryCategory? = null
    private var lastFolder: Int? = null
    private var initialized = false
    private var lastDirection = 1

    fun direction(tab: FavoriteViewTab, detail: Long?, history: HistoryCategory, folder: Int): Int {
        if (initialized) {
            val next = when {
                lastDetail != detail -> if (detail != null) 1 else -1
                lastTab != tab -> if (tab.ordinal > (lastTab?.ordinal ?: 0)) 1 else -1
                lastHistory != history -> if (history.ordinal > (lastHistory?.ordinal ?: 0)) 1 else -1
                lastFolder != folder -> if (folder > (lastFolder ?: 0)) 1 else -1
                else -> lastDirection
            }
            lastDirection = next
        }
        lastTab = tab
        lastDetail = detail
        lastHistory = history
        lastFolder = folder
        initialized = true
        return lastDirection
    }
}

@Composable
private fun rememberLibraryRows(content: LibraryModeContent, mode: Int, category: HistoryCategory) =
    remember(content.folderVideos, content.historyEntries, content.watchLaterEntries, mode, category) {
        when (mode) {
            0 -> content.folderVideos
            1 -> content.historyEntries
                .filter { category == HistoryCategory.All || it.historyCategory() == category }
                .map { it.toVideoItem() }
            else -> content.watchLaterEntries.map { it.toVideoItem() }
        }
    }

/** 空列表提示：放在内容区中间，而不是缩在左上角。 */
internal fun androidx.compose.foundation.lazy.grid.LazyGridScope.libraryEmptyItem(
    mode: Int, historyCategory: HistoryCategory,
) {
    item(key = "library-empty", span = { GridItemSpan(maxLineSpan) }) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxWidth().height(320.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = when {
                    mode == 0 -> "这个收藏夹还没有视频"
                    mode == 1 && historyCategory != HistoryCategory.All -> "该分类下暂无观看记录"
                    else -> "暂时没有内容"
                },
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
internal fun LibraryModeEffects(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState, layout: LibraryModeLayout, actions: LibraryModeActions,
    enableLoadMore: Boolean = true,
) {
    if (layout.isActive && enableLoadMore) {
        LaunchedEffect(gridState, actions.owner, enableLoadMore) {
            snapshotFlow { gridState.layoutInfo.totalItemsCount to gridState.canScrollForward }.collect { (total, canScroll) ->
                if (total > 0 && !canScroll) actions.onLoadMore()
            }
        }
    }
    val ui = remember { LibraryGridPresentationStateHolder(layout.scrollTopTick) }
    LaunchedEffect(layout.scrollTopTick, layout.isActive) {
        if (!layout.isActive) { ui.seenScrollTop = layout.scrollTopTick; return@LaunchedEffect }
        if (layout.scrollTopTick == ui.seenScrollTop) return@LaunchedEffect
        ui.seenScrollTop = layout.scrollTopTick
        if (layout.scrollTopTick > 0) gridState.animateScrollToItem(0)
    }
}

/** 单个分类页的「回到顶部」消费进度。 */
private class LibraryGridPresentationStateHolder(tick: Int) {
    var seenScrollTop by mutableIntStateOf(tick)
}

internal fun androidx.compose.foundation.lazy.grid.LazyGridScope.libraryGridHeader(
    content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions,
    historyCategory: HistoryCategory = HistoryCategory.All,
    onHistoryCategory: (HistoryCategory) -> Unit = {},
    onFavoriteTabSelect: (FavoriteViewTab) -> Unit = actions.favorite.onSelectTab,
) {
    val mode = layout.mode
    val detailFolder = if (mode == 0) content.detailFolderId?.let { id ->
        content.folders.firstOrNull { it.id == id }
    } else null
    if (detailFolder != null) {
        item(key = "favorite-detail-header", span = { GridItemSpan(maxLineSpan) }) {
            LibraryFavoriteDetailHeader(detailFolder)
        }
    } else {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
            TeakLargeTitle(
                title = layout.title,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        if (layout.showModeTabs) {
            item(key = "modes", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TeakPagerTabs(
                        options = MODES,
                        selected = mode,
                        onSelect = actions.onSelectMode,
                        itemWidth = 96.dp,
                        backdrop = null,
                        plain = true,
                        position = layout.modeProgress,
                    )
                }
            }
        }
        if (mode == 0 && content.detailFolderId == null &&
            !(content.favoriteTab == FavoriteViewTab.Subscriptions && content.favorite.collected.detail.activeItem != null)
        ) {
            item(key = "favorite-tabs", span = { GridItemSpan(maxLineSpan) }) {
                LibraryFavoriteTabBar(content.favoriteTab, onFavoriteTabSelect)
            }
        }
    }
    if (mode == 1) {
        item(key = "history-categories", span = { GridItemSpan(maxLineSpan) }) {
            LibraryHistoryCategoryBar(historyCategory, onHistoryCategory)
        }
    }
}

internal fun androidx.compose.foundation.lazy.grid.LazyGridScope.libraryGridFooter(
    content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions,
) {
    val mode = layout.mode; val canLoadMore = content.canLoadMore
    val folderVideos = content.folderVideos; val historyEntries = content.historyEntries; val watchLaterEntries = content.watchLaterEntries
    val error = content.error; val onLoadMore = actions.onLoadMore
    if (canLoadMore) {
        item(key = "load-more", span = { GridItemSpan(maxLineSpan) }) {
            // 滑到底时这个哨兵会被组合，随即请求下一页；用列表长度做 key，
            // 新数据到达后如果还没到底，会再次触发。
            val dataSize = if (mode == 0) folderVideos.size else if (mode == 1) {
                historyEntries.size
            } else {
                watchLaterEntries.size
            }
            LaunchedEffect(actions.owner, dataSize) {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "HISTORY",
                    "bottom sentinel mode=$mode size=$dataSize canLoadMore=$canLoadMore",
                )
                onLoadMore()
            }
            Spacer(Modifier.height(1.dp))
        }
    }

    error?.let { message ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = message,
                modifier = Modifier.padding(vertical = 20.dp),
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 13.sp,
            )
        }
    }
}
