package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.grid.LazyGridDefaults
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

internal fun shouldWarmHomeGrid(
    widthDp: Float, columns: Int, largeCards: Boolean, total: Int,
    firstIndex: Int, firstOffset: Int, lastVisible: Int,
): Boolean = widthDp >= 600 && columns >= 4 && !largeCards && total >= 12 &&
    firstIndex == 0 && firstOffset == 0 && lastVisible in 0 until total - 1

private class HomeGridFirstFill {
    var window by mutableStateOf<LazyLayoutCacheWindow?>(null)
}

/** 不裁切数据。由网格测量所有可见行（含半行），下一帧才允许空闲预取屏外一行。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberHomeGridCacheWindow(
    state: HomeFeedState, grid: LazyGridState, width: Dp, largeCards: Boolean,
): LazyLayoutCacheWindow {
    val defaultWindow = LazyGridDefaults.cacheWindow(grid)
    val density = LocalDensity.current
    val fill = remember(grid, width, largeCards, density) {
        if (width >= 600.dp && !largeCards && grid.layoutInfo.totalItemsCount == 0) HomeGridFirstFill() else null
    } ?: return defaultWindow
    LaunchedEffect(fill) {
        val layout = snapshotFlow { grid.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        val batch = state.videos
        val last = layout.visibleItemsInfo.last()
        if (state.refreshBoundary != null || layout.totalItemsCount != batch.size + 1) return@LaunchedEffect
        val warm = shouldWarmHomeGrid(
            width.value, layout.maxSpan, largeCards, batch.size,
            grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset, last.index,
        )
        if (!warm) return@LaunchedEffect

        withFrameNanos { }
        fun finished() = state.refreshing || state.loadingMore || state.videos !== batch
        if (finished() || grid.isScrollInProgress || grid.canScrollBackward) return@LaunchedEffect
        val rowHeight = with(density) { (last.size.height + layout.mainAxisItemSpacing).toDp() }
        fill.window = LazyLayoutCacheWindow(ahead = rowHeight, isNonScrollCachingEnabled = true)
        // 首次拖动中保留已预取的行，停稳或数据换批后交还默认策略。
        snapshotFlow { finished() || (!grid.isScrollInProgress && grid.canScrollBackward) }.first { it }
        fill.window = null
    }
    return fill.window ?: defaultWindow
}
