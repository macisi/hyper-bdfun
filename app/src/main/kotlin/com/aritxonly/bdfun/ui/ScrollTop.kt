package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.material.TeakGlassIconButton
import kotlinx.coroutines.launch

/** 第一项之前还有 3 项左右时认为已经离开顶部，足够避免刚打开就闪出按钮。 */
internal fun scrolledEnoughForScrollTop(index: Int, offset: Int): Boolean =
    index >= 3 || (index == 2 && offset > 0)

/**
 * 滚动方向门控的「回到顶部」可见性状态机：
 * - 接近顶部时始终隐藏；
 * - 离顶后只有向上轻滑才浮现，避免常驻压住右列卡片封面角标；
 * - 继续向下浏览时自动收起。
 */
internal class ScrollTopVisibilityTracker(
    private val showUpDeltaPx: Int = 12,
    private val hideDownDeltaPx: Int = 24,
) {
    private var initialized = false
    private var prevIndex = 0
    private var prevOffset = 0
    private var visible = false

    fun update(index: Int, offset: Int): Boolean {
        if (!initialized) {
            initialized = true
            prevIndex = index
            prevOffset = offset
            visible = false
            return false
        }
        if (!scrolledEnoughForScrollTop(index, offset)) {
            visible = false
            prevIndex = index
            prevOffset = offset
            return false
        }
        val movingUp = index < prevIndex || (index == prevIndex && offset < prevOffset - showUpDeltaPx)
        val movingDown = index > prevIndex || (index == prevIndex && offset > prevOffset + hideDownDeltaPx)
        if (movingUp) {
            visible = true
            prevIndex = index
            prevOffset = offset
        } else if (movingDown) {
            visible = false
            prevIndex = index
            prevOffset = offset
        } else if (index != prevIndex) {
            prevIndex = index
            prevOffset = offset
        }
        return visible
    }
}

@Composable
fun BoxScope.ScrollTopButton(settings: SettingsBindings, bottomObstruction: Dp = 0.dp) {
    val scrollTopBus = LocalPageChromeState.current
    val action = scrollTopBus.action
    val page = scrollTopBus.page
    val enabled = settings.scrollTopEnabled && page != null && settings.isScrollTopPageEnabled(page)
    val shown = enabled && action != null && scrollTopBus.scrolled
    val glyphColor = teakGlassGlyphColor()
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val start = settings.scrollTopSide == 0
    val navigationBottom = rememberNavigationBarBottom()
    // 紧贴底部控制栏上方 12dp，不再按屏高 10% 上浮撞到视频封面推荐角标。
    val bottomPadding = navigationBottom + if (bottomObstruction > 0.dp) bottomObstruction + 12.dp else 16.dp
    AnimatedVisibility(
        visible = shown,
        modifier = Modifier
            .align(if (start) Alignment.BottomStart else Alignment.BottomEnd)
            .padding(
                start = if (start) 12.dp else 0.dp,
                end = if (start) 0.dp else 12.dp,
                bottom = bottomPadding,
            ),
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        // 淡入淡出的离屏层要覆盖圆钮外的投影，避免按按钮的方形边界截断。
        val opacity = transition.animateFloat(
            transitionSpec = { tween(if (targetState == EnterExitState.Visible) 180 else 140) },
            label = "scrollTopOpacity",
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        Box(Modifier.size(40.dp).graphicsLayer {
            outsets = LayerOutsets(24.dp)
            alpha = opacity.value
        }) {
            TeakGlassIconButton(onClick = { action?.invoke() }, modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier.fillMaxSize().background(neoFloatingGlassVeil(isDark)),
                    contentAlignment = Alignment.Center,
                ) {
                    AppGlyph(teakIcons.drawables.ArrowUp, glyphColor, size = 18.dp)
                }
            }
        }
    }
}

@Composable
fun RegisterScrollTop(state: LazyListState, page: String) {
    BindScrollTop(
        key = state,
        page = page,
        scrollToTop = { state.animateScrollToItem(0) },
        position = { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset },
    )
}

@Composable
fun RegisterScrollTop(state: LazyGridState, page: String) {
    BindScrollTop(
        key = state,
        page = page,
        scrollToTop = { state.animateScrollToItem(0) },
        position = { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset },
    )
}

@Composable
fun RegisterScrollTop(state: LazyStaggeredGridState, page: String) {
    BindScrollTop(
        key = state,
        page = page,
        scrollToTop = { state.animateScrollToItem(0) },
        position = { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset },
    )
}

@Composable
private fun BindScrollTop(
    key: Any,
    page: String,
    scrollToTop: suspend () -> Unit,
    position: () -> Pair<Int, Int>,
) {
    val scrollTopBus = LocalPageChromeState.current
    val currentScrollToTop by rememberUpdatedState(scrollToTop)
    val currentPosition by rememberUpdatedState(position)
    val scope = rememberCoroutineScope()
    val action: () -> Unit = { scope.launch { currentScrollToTop() } }
    DisposableEffect(scrollTopBus, key, page) {
        scrollTopBus.action = action
        scrollTopBus.page = page
        scrollTopBus.scrolled = false
        onDispose {
            if (scrollTopBus.action === action) {
                scrollTopBus.action = null
                scrollTopBus.page = null
                scrollTopBus.scrolled = false
            }
        }
    }
    LaunchedEffect(scrollTopBus, key, page) {
        val tracker = ScrollTopVisibilityTracker()
        snapshotFlow { currentPosition() }.collect { (index, offset) ->
            scrollTopBus.scrolled = tracker.update(index, offset)
        }
    }
}
