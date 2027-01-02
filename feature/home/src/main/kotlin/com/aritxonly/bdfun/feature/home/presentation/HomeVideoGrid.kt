package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.homeLargeCardColumns
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.BindLazyScrollLimitFeedback
import top.yukonga.miuix.kmp.utils.overScrollVertical

internal fun resolveHomeGridColumnCount(
    width: Dp,
    height: Dp,
    largeCards: Boolean,
    smallestWidthDp: Int,
    density: androidx.compose.ui.unit.Density,
): Int = when {
    largeCards -> homeLargeCardColumns(width.value, height.value, smallestWidthDp)
    width >= 560.dp -> with(density) {
        val availPx = (width - 20.dp).roundToPx().coerceAtLeast(0)
        val spacingPx = 8.dp.roundToPx()
        val minPx = 172.dp.roundToPx()
        ((availPx + spacingPx) / (minPx + spacingPx)).coerceAtLeast(1)
    }
    else -> 2
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeVideoGrid(
    state: HomeFeedState, gridState: LazyGridState, largeCards: Boolean, autoPlay: HomeLargeCardAutoPlay,
    width: Dp, height: Dp, statusBarTop: Dp,
    ui: HomePresentationStateHolder,
    scope: kotlinx.coroutines.CoroutineScope, onOpenVideo: (VideoItem) -> Unit, host: HomePresentationHost,
) {
    val smallestWidthDp = LocalConfiguration.current.smallestScreenWidthDp
    val density = LocalDensity.current
    val columnCount = remember(width, height, largeCards, smallestWidthDp, density) {
        resolveHomeGridColumnCount(width, height, largeCards, smallestWidthDp, density)
    }
    SideEffect { state.setAlignmentColumns(columnCount) }
    // 列定义与内边距只在宽度/样式变化时重建，避免每次重组都让整张网格重新测量。
    val columns = remember(width, height, largeCards, smallestWidthDp, host) {
        when {
            // 大卡：大型设备横屏 4 列、中型横屏 2 列，竖屏和手机始终 1 列（规则见 core:domain）。
            largeCards -> GridCells.Fixed(
                homeLargeCardColumns(width.value, height.value, smallestWidthDp),
            )
            width >= 560.dp -> host.gridCells(172.dp, 250.dp)
            else -> GridCells.Fixed(2)
        }
    }
    val contentPadding = remember(host, statusBarTop) {
        PaddingValues(
            start = 10.dp,
            top = host.topBarHeight + statusBarTop + 10.dp,
            end = 10.dp,
            // 让最后一排卡片能滚出悬浮底栏
            bottom = 104.dp,
        )
    }
    BindLazyScrollLimitFeedback(gridState, isVertical = true)
    LazyVerticalGrid(
        columns = columns,
        state = gridState,
        cacheWindow = rememberHomeGridCacheWindow(state, gridState, width, largeCards),
        // 在网格的 post-fling 回调处理剩余速度，不等待外层分页或刷新结束。
        modifier = Modifier.fillMaxSize().overScrollVertical(),
        overscrollEffect = null,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val videos = state.videos
        val boundary = state.refreshBoundary?.takeIf { it in 1 until videos.size }
        if (boundary == null) {
            homeVideoItems(state, largeCards, autoPlay, ui, onOpenVideo, host, videos)
        } else {
            homeVideoItems(state, largeCards, autoPlay, ui, onOpenVideo, host, videos.subList(0, boundary))
            item(key = "refresh-boundary", span = { GridItemSpan(maxLineSpan) }, contentType = "refresh_boundary") {
                HomeRefreshBoundary(state::requestRefresh)
            }
            homeVideoItems(state, largeCards, autoPlay, ui, onOpenVideo, host, videos.subList(boundary, videos.size))
        }
        if (videos.isNotEmpty()) {
            item(key = "footer", span = { GridItemSpan(maxLineSpan) }, contentType = "home_footer") { HomeFeedFooter(state, scope) }
        }
    }

}
