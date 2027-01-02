package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.theme.LocalTeakContentColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

data class VideoDetailPaneState(
    val fullscreen: Boolean, val pictureInPicture: Boolean, val splitPanes: Boolean,
    val paneLayout: VideoPaneLayout, val playerBlockHeight: androidx.compose.ui.unit.Dp,
    val statusBarTop: androidx.compose.ui.unit.Dp,
    val freeformCanvas: Boolean = false,
    val metaReady: Boolean = true,
)
val LocalVideoDetailListState = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.foundation.lazy.LazyListState?> { null }

private class PortraitPaneStateHolder { var size by mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun androidx.compose.foundation.layout.BoxScope.VideoDetailPager(
    state: VideoDetailPaneState, pager: androidx.compose.foundation.pager.PagerState,
    collapseConnection: NestedScrollConnection, metadata: @Composable () -> Unit,
    tail: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
    comments: @Composable (androidx.compose.ui.unit.Dp) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val fullscreen = state.fullscreen
    val pictureInPicture = state.pictureInPicture
    val freeformCanvas = state.freeformCanvas
    // 展开/收起过程中详情页继续垫在播放器下面，等播放器完全盖住再隐藏；
    // 否则中间会先露出页面背景（竖屏模式是黑底），看起来像闪一下黑屏。
    val fullscreenProgress = com.aritxonly.teakui.chrome.rememberManualProgress(
        if (fullscreen) 1f else 0f, 240f,
    )
    val theaterCollapsed = state.paneLayout.isTheaterWindow
    val contentAlpha = when {
        pictureInPicture || freeformCanvas || theaterCollapsed -> 0f
        fullscreen && fullscreenProgress >= 1f -> 0f
        else -> 1f
    }
    val splitPanes = state.splitPanes
    val paneLayout = state.paneLayout
    val listState = LocalVideoDetailListState.current ?: rememberLazyListState()
    if (pager.currentPage == 0) TrackTeakPageScroll(listState)

    // 全屏时只隐藏、不卸载：否则退回竖屏评论列表会整段重载
    run {
        // 全屏时强制沿用竖屏尺寸，别让 LazyColumn 在横屏里重新测量、
        // 把底部已经组合好的「相关推荐」扔掉，退出全屏后又重新淡入一遍。
        val portrait = remember { PortraitPaneStateHolder() }
        val density = LocalDensity.current
        val freezePortrait = (fullscreen || pictureInPicture || freeformCanvas) &&
            portrait.size.width > 0 && portrait.size.height > 0
        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .then(
                    if (freezePortrait) {
                        with(density) {
                            Modifier.size(
                                portrait.size.width.toDp(),
                                portrait.size.height.toDp(),
                            )
                        }
                    } else if (splitPanes || theaterCollapsed) {
                        Modifier.width(paneLayout.detailsWidthDp.dp).fillMaxHeight()
                            .background(LocalTeakContentColors.current.background)
                    } else {
                        Modifier.fillMaxSize()
                    },
                )
                .onSizeChanged {
                    if (!fullscreen && !pictureInPicture && !freeformCanvas && !theaterCollapsed) portrait.size = it
                }
                .graphicsLayer { alpha = contentAlpha }
                .blockTouches(fullscreen || pictureInPicture || freeformCanvas || theaterCollapsed),
        ) {
            VideoDetailPagerContent(state, pager, collapseConnection, listState, metadata, tail, comments, maxWidth)
        }
    }

}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun VideoDetailPagerContent(
    state: VideoDetailPaneState, pager: androidx.compose.foundation.pager.PagerState,
    collapseConnection: NestedScrollConnection, listState: androidx.compose.foundation.lazy.LazyListState,
    metadata: @Composable () -> Unit, tail: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
    comments: @Composable (Dp) -> Unit, commentsWidth: Dp,
) {
    val splitPanes = state.splitPanes
    val statusBarTop = state.statusBarTop
    val playerBlockHeight = state.playerBlockHeight
    val baseViewConfig = LocalViewConfiguration.current
    val pagerViewConfig = remember(baseViewConfig) {
        object : ViewConfiguration by baseViewConfig {
            override val touchSlop: Float = baseViewConfig.touchSlop * 1.6f
        }
    }
    val flingBehavior = PagerDefaults.flingBehavior(
        state = pager,
        snapPositionalThreshold = 0.35f,
        snapAnimationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 900f),
    )
    // 先提交播放器和可见页。相邻页的预加载错开首帧，直接滑动时 Pager 仍会立即组合目标页。
    var preload by remember(pager) { mutableStateOf(false) }
    if (state.metaReady && !preload) {
        LaunchedEffect(pager) {
            val start = withFrameNanos { it }
            var last = start
            var stable = 0
            while (stable < 3 && last - start < 800_000_000L) {
                val now = withFrameNanos { it }
                stable = if (now - last <= 20_000_000L) stable + 1 else 0
                last = now
            }
            preload = true
        }
    }
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    var settling by remember(pager) { mutableStateOf(false) }
    val moving = pager.isScrollInProgress
    LaunchedEffect(pager, moving, dragging) {
        settling = false
        if (moving && !dragging) {
            withFrameNanos { }
            if (pager.isScrollInProgress && !dragging) settling = true
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides pagerViewConfig) {
        HorizontalPager(
            state = pager,
            userScrollEnabled = !settling || !moving || dragging,
            flingBehavior = flingBehavior,
            // 内层合集横滑到边界时，剩余惯性留给列表自己的回弹效果。
            pageNestedScrollConnection = androidx.compose.runtime.remember {
                object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {}
            },
            // 两页都保持 compose：切到简介再回来，评论列表不重载
            beyondViewportPageCount = if (preload) 1 else 0,
            // 只有两页：到边后再往外滑不要任何回弹动画
            overscrollEffect = null,
            // 允许左右滑动；tab 直接读 pager.currentPage，会跟着一起动
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(collapseConnection),
        ) { page ->
            CompositionLocalProvider(LocalViewConfiguration provides baseViewConfig) {
                if (page == 0) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = (if (splitPanes || state.paneLayout.isTheaterWindow) statusBarTop else playerBlockHeight) + 52.dp,
                            bottom = 32.dp,
                        ),
                    ) {
                        item(key = "meta", contentType = "video_meta") { metadata() }
                        tail()
                    }
                } else {
                    comments(commentsWidth)
                }
            }
        }
    }
}
