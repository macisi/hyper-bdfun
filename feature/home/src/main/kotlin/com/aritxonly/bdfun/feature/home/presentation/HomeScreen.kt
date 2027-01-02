package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.foundation.layout.BoxWithConstraints

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.home.application.HomeFeedBannerKind
import top.yukonga.miuix.kmp.utils.LocalOverScrollState
import top.yukonga.miuix.kmp.utils.OverScrollState

private val HomePullRefreshTexts = listOf("下拉刷新", "松手刷新", "正在刷新...", "")

@Composable
fun HomeScreen(
    state: HomeFeedState,
    onOpenVideo: (VideoItem) -> Unit,
    cardStyle: Int = 0,
    autoPlay: HomeLargeCardAutoPlay = HomeLargeCardAutoPlay(),
    host: HomePresentationHost,
    interactive: Boolean = true,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val scope = rememberCoroutineScope()
    val ui = remember { HomePresentationStateHolder() }
    val overScrollState = remember { OverScrollState() }
    var pullIndicatorActive by remember { mutableStateOf(false) }
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val largeCards = cardStyle == 1
    HomeInstanceEffect(host)
    HomeFeedEffects(state, gridState, largeCards)
    val focused = interactive && androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    HomeExposureEffect(state, gridState, focused && ui.actionVideo == null)
    HomeLargeCardAutoPlayEffect(state, gridState, ui, enabled = largeCards && autoPlay.enabled && focused)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (ui.pressPoint != androidx.compose.ui.geometry.Offset.Zero) {
            com.aritxonly.teakui.navigation.TeakMorphPointAnchor(ui.pointMenuState, ui.pressPoint)
        }
        androidx.compose.runtime.CompositionLocalProvider(
            LocalHomeBlurredBvids provides state.blurredBvids,
            LocalHomeUndoAction provides state::undoDismiss,
            LocalHomeUndoMessages provides state.undoMessages,
            LocalOverScrollState provides overScrollState,
        ) {
            com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
                isRefreshing = state.refreshing,
                onRefresh = { scope.launch { state.refresh() } },
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = host.topBarHeight + statusBarTop),
                refreshTexts = HomePullRefreshTexts,
                onRefreshActiveChange = { pullIndicatorActive = it },
            ) {
                HomeVideoGrid(
                    state, gridState, largeCards, autoPlay,
                    maxWidth, maxHeight, statusBarTop,
                    ui, scope, onOpenVideo, host,
                )
            }
            HomeFeedBanner(
                banner = state.banner?.takeUnless { pullIndicatorActive && it.kind !is HomeFeedBannerKind.PendingFresh },
                onApplyPendingFresh = {
                    state.applyPendingFresh()
                    scope.launch { gridState.animateScrollToItem(0) }
                },
                onDismiss = state::clearBanner,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = host.topBarHeight + statusBarTop + 8.dp, start = 24.dp, end = 24.dp)
                    .zIndex(20f),
            )
            val skeletonColumns = resolveHomeGridColumnCount(
                width = maxWidth,
                height = maxHeight,
                largeCards = largeCards,
                smallestWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp,
                density = androidx.compose.ui.platform.LocalDensity.current,
            )
            HomeFeedStatus(
                state = state,
                scope = scope,
                host = host,
                topPadding = host.topBarHeight + statusBarTop + 10.dp,
                largeCards = largeCards,
                columnCount = skeletonColumns,
            )
        }
    }
    androidx.compose.runtime.LaunchedEffect(ui.openPointMenu, state.menuVideo) {
        if (ui.openPointMenu) {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            ui.pointMenuState.openWithAnchorCopy(false)
            ui.openPointMenu = false
        }
    }
}

@Composable
private fun HomeInstanceEffect(host: HomePresentationHost, interactive: Boolean = true) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        host.onEnter()
        onDispose {
            host.onExit()
        }
    }
}
