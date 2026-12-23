package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.flow.drop

private const val TOP_PREFETCH_COUNT = 8
private const val PREFETCH_DEDUPE_CAP = 64

@Composable
internal fun HomeFeedEffects(state: HomeFeedState, largeCards: Boolean = false) {
    DisposableEffect(state) {
        onDispose { state.commitDismiss() }
    }
    LaunchedEffect(state) { state.ensureLoaded() }
    HomeCoverPrefetchEffect(state = state, largeCards = largeCards)
    NativeRefreshToTopEffect(
        request = state.refreshRequest,
        isBusy = { state.refreshing || state.loading },
        scrollToTop = { state.gridState.animateScrollToItem(0) },
        refresh = { state.refresh() },
    )

    // 滚到接近底部就预取下一页
    LaunchedEffect(state) {
        snapshotFlow { state.gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            // 进入页面/从视频页返回时首次布局会重发一次当前索引，不能把它当成用户滑到底。
            .drop(1)
            .collect { last ->
                val boundaryOffset = if (state.refreshBoundary == null) 0 else 1
                val lead = if (state.optimizationEnabled) {
                    maxOf(2, state.gridState.layoutInfo.visibleItemsInfo.size * 2)
                } else {
                    2
                }
                if (state.videos.isNotEmpty() && last >= state.videos.size + boundaryOffset - lead) {
                    state.loadMore()
                }
            }
    }
}

@Composable
internal fun HomeStaleRefreshEffect(state: HomeFeedState, focused: Boolean) {
    var wasFocused by remember(state) { mutableStateOf(focused) }
    LaunchedEffect(state, focused) {
        val regainedFocus = !wasFocused && focused
        wasFocused = focused
        if (regainedFocus) {
            state.refreshIfStale()
        }
    }
}

@Composable
private fun HomeCoverPrefetchEffect(state: HomeFeedState, largeCards: Boolean) {
    val context = LocalContext.current
    val topCovers = remember(state.videos) {
        state.videos.asSequence()
            .map { it.cover }
            .filter { it.isNotBlank() }
            .take(TOP_PREFETCH_COUNT)
            .toList()
    }
    val prefetched = remember(state) { LinkedHashSet<String>() }
    LaunchedEffect(context, topCovers, largeCards) {
        if (topCovers.isEmpty()) return@LaunchedEffect
        val loader = SingletonImageLoader.get(context)
        val imageSize = if (largeCards) 1080 else 720
        for (cover in topCovers) {
            val key = "$imageSize|$cover"
            if (!prefetched.add(key)) continue
            while (prefetched.size > PREFETCH_DEDUPE_CAP) {
                val iter = prefetched.iterator()
                iter.next()
                iter.remove()
            }
            val request = ImageRequest.Builder(context)
                .data(cover)
                .size(imageSize)
                .build()
            loader.enqueue(request)
        }
    }
}
