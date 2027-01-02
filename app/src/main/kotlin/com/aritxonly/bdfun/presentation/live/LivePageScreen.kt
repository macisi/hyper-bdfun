package com.aritxonly.bdfun.presentation.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.BindLazyScrollLimitFeedback
import com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh
import com.aritxonly.bdfun.feature.home.presentation.NativeRefreshToTopEffect
import com.aritxonly.bdfun.navigateToLiveRoom
import com.aritxonly.bdfun.ui.BoundedVideoGridCells
import com.aritxonly.bdfun.ui.HomeTopBarHeight
import com.aritxonly.bdfun.ui.LocalContentSwitch
import com.aritxonly.bdfun.ui.contentSwitchItem
import com.aritxonly.bdfun.ui.rememberContentSwitch
import com.aritxonly.bdfun.ui.rememberStatusBarTop
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * 首页「直播」频道。
 * 网格边距、断点、弹性过滑与边界触感和推荐页完全对齐，避免横滑切 Tab 时边缘跳动。
 */
@Composable
internal fun LivePage(
    state: LivePageStateHolder,
    loggedIn: Boolean,
    topBarHeight: Dp = HomeTopBarHeight,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statusBarTop = rememberStatusBarTop()
    val density = LocalDensity.current
    LivePageEffects(state, gridState)
    // 切分区时只有下面的卡片滑进来，关注行和分区标签留在原地。
    val contentSwitch = rememberContentSwitch(state.selectedKey, state.contentDirection)

    CompositionLocalProvider(LocalContentSwitch provides contentSwitch) {
        AppPullToRefresh(
            isRefreshing = state.refreshing,
            onRefresh = { scope.launch { state.refresh() } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusBarTop + topBarHeight),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columnCount = remember(maxWidth, density) {
                    if (maxWidth >= 560.dp) with(density) {
                        val availPx = (maxWidth - 20.dp).roundToPx().coerceAtLeast(0)
                        val spacingPx = 8.dp.roundToPx()
                        val minPx = 172.dp.roundToPx()
                        ((availPx + spacingPx) / (minPx + spacingPx)).coerceAtLeast(1)
                    } else 2
                }
                val columns = remember(maxWidth) {
                    if (maxWidth >= 560.dp) BoundedVideoGridCells(172.dp, 250.dp) else GridCells.Fixed(2)
                }
                BindLazyScrollLimitFeedback(gridState, isVertical = true)
                LazyVerticalGrid(
                    columns = columns,
                    state = gridState,
                    modifier = Modifier.fillMaxSize().overScrollVertical(),
                    overscrollEffect = null,
                    contentPadding = PaddingValues(
                        start = 10.dp,
                        end = 10.dp,
                        top = topBarHeight + statusBarTop + 10.dp,
                        bottom = 104.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    liveFollowSection(state) { navigateToLiveRoom(context, it) }
                    liveLoginPromptSection(loggedIn, state.followers.isEmpty())
                    liveAreaSection(state, scope)
                    items(state.cards, key = { it.roomId }, contentType = { "live_card" }) { live ->
                        LiveGridCard(live, modifier = Modifier.contentSwitchItem()) {
                            navigateToLiveRoom(context, live.roomId)
                        }
                    }
                    livePageStateItems(state, scope, columnCount)
                }
            }
        }
    }
}

@Composable
private fun LivePageEffects(state: LivePageStateHolder, gridState: LazyGridState) {
    LaunchedEffect(state) { state.ensureLoaded() }
    NativeRefreshToTopEffect(
        request = state.refreshRequest,
        isBusy = { state.refreshing || state.loading },
        scrollToTop = { gridState.animateScrollToItem(0) },
        refresh = { state.refresh() },
    )
    // 滚到底部预取下一页：与推荐页同一套（drop(1) 忽略首次布局，按卡片数比较）
    LaunchedEffect(state, gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .drop(1)
            .collect { (last, total) ->
                if (state.cards.isNotEmpty() && !state.loading && !state.loadingMore && !state.refreshing &&
                    state.loadMoreError == null && !state.endReached && total > 0 && last >= total - 3
                ) {
                    state.loadMore()
                }
            }
    }
}
