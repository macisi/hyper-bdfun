package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.design.BindLazyScrollLimitFeedback
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh
import com.aritxonly.bdfun.feature.pgc.application.BangumiRankBoardStateHolder
import com.aritxonly.bdfun.presentation.common.fullBleedHorizontal
import com.aritxonly.bdfun.ui.rememberStatusBarTop
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

internal fun resolveRankBoardColumnCount(maxWidthDp: Float): Int = if (maxWidthDp >= 600f) 2 else 1

/**
 * 单榜全量页：与热门页统一「手机单列横卡 + 平板 2 列横卡」，顶部支持同频道胶囊切榜与下拉刷新。
 */
@Composable
internal fun BangumiRankBoardScreen(
    holder: BangumiRankBoardStateHolder,
    fallbackTitle: String = "排行榜",
    onOpenSeason: (Long) -> Unit,
) {
    val ui by holder.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val statusBarTop = rememberStatusBarTop()
    val horizontalPadding = 12.dp

    TrackTeakPageScroll(gridState)
    BindLazyScrollLimitFeedback(gridState, isVertical = true)
    LaunchedEffect(holder) { holder.ensureLoaded() }

    var lastSelectedTab by remember(holder) { mutableIntStateOf(ui.selectedIndex) }
    LaunchedEffect(ui.selectedIndex) {
        if (lastSelectedTab != ui.selectedIndex) {
            lastSelectedTab = ui.selectedIndex
            gridState.scrollToItem(0)
        }
    }

    val activeTitle = ui.activeTab?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = resolveRankBoardColumnCount(maxWidth.value)
        AppPullToRefresh(
            isRefreshing = ui.refreshing,
            onRefresh = { scope.launch { holder.refresh() } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusBarTop + TeakChromeDefaults.TopBarHeight),
        ) {
            RankBoardGrid(
                ui = ui,
                activeTitle = activeTitle,
                columns = columns,
                gridState = gridState,
                horizontalPadding = horizontalPadding,
                statusBarTop = statusBarTop,
                onSelectTab = { index -> scope.launch { holder.selectTab(index) } },
                onRetry = { scope.launch { holder.retry() } },
                onRefresh = { scope.launch { holder.refresh() } },
                onOpenSeason = onOpenSeason,
            )
        }
    }
}

@Composable
private fun RankBoardGrid(
    ui: com.aritxonly.bdfun.feature.pgc.application.BangumiRankBoardUiState,
    activeTitle: String,
    columns: Int,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    horizontalPadding: Dp,
    statusBarTop: Dp,
    onSelectTab: (Int) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSeason: (Long) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize().overScrollVertical(),
        overscrollEffect = null,
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = statusBarTop + TeakChromeDefaults.ContentTopPadding,
            bottom = TeakChromeDefaults.ContentBottomPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "rank-board-header", span = { GridItemSpan(maxLineSpan) }, contentType = "rank_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TeakLargeTitle(title = activeTitle)
                if (ui.tabs.size > 1) {
                    RankBoardTabRow(ui.tabs, ui.selectedIndex, horizontalPadding, onSelectTab)
                }
                if (ui.note.isNotBlank()) {
                    Text(ui.note, color = colors.onBackgroundVariant, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
        }
        when {
            ui.entries.isEmpty() && ui.loading -> {
                item(key = "rank-board-skeleton", span = { GridItemSpan(maxLineSpan) }) {
                    RankBoardSkeletonGrid(columns)
                }
            }
            ui.entries.isEmpty() -> {
                item(key = "rank-board-empty", span = { GridItemSpan(maxLineSpan) }) {
                    RankBoardErrorBox(message = ui.error ?: "暂无内容", onRetry = onRetry)
                }
            }
            else -> {
                items(ui.entries, key = { "${ui.selectedIndex}-${it.seasonId}" }, contentType = { "rank_row" }) { entry ->
                    RankBoardRow(entry = entry, columns = columns, onClick = { onOpenSeason(entry.seasonId) })
                }
                item(key = "rank-board-footer", span = { GridItemSpan(maxLineSpan) }) {
                    RankBoardFooter(entryCount = ui.entries.size, error = ui.error, onRefresh = onRefresh)
                }
            }
        }
    }
}

@Composable
private fun RankBoardFooter(entryCount: Int, error: String?, onRefresh: () -> Unit) {
    val footerText = error?.let { "$it · 下拉或点击重试" } ?: "已展示当前榜单前 $entryCount 名"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .then(if (error != null) Modifier.clickable(onClick = onRefresh) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(footerText, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 12.sp)
    }
}

@Composable
private fun RankBoardTabRow(
    tabs: List<com.aritxonly.bdfun.core.model.pgc.BangumiRankTab>,
    selectedIndex: Int,
    horizontalBleed: Dp,
    onSelect: (Int) -> Unit,
) {
    val chips = remember(tabs) {
        tabs.mapIndexed { index, tab -> TeakChip(index, tab.title) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fullBleedHorizontal(horizontalBleed),
    ) {
        TeakSlidingChipRow(
            chips = chips,
            selectedKey = selectedIndex.coerceIn(tabs.indices),
            onSelect = { chip -> (chip.key as? Int)?.let(onSelect) },
            contentStartPadding = horizontalBleed,
            verticalPadding = 2.dp,
            elasticTravel = true,
        )
    }
}

@Composable
private fun RankBoardErrorBox(message: String, onRetry: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(message, color = colors.onBackgroundVariant, fontSize = 13.sp)
        Text(
            text = "点击重试",
            color = colors.primary,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(HyperCornerShape(8.dp))
                .clickable(onClick = onRetry)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
