package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun CommentPageThread(runtime: CommentPageRuntime, layout: CommentScreenLayout, fullscreenProgress: State<Float>? = null) {
    val host = LocalCommentThreadOverlayHost.current
    // 全屏评论面板自己就在最上层，楼中楼直接铺在评论页上；页面没提供覆盖槽时同理。
    if (host == null || fullscreenProgress != null) {
        CommentThreadSheetFor(runtime, layout, fullscreenProgress)
        return
    }
    // 普通页面：只把楼中楼登记给页面顶层渲染，否则 Tab 条 / 回复条会压在面板上。
    val binding = remember(runtime) { CommentThreadOverlayBinding(runtime) }
    SideEffect { binding.layout = layout }
    DisposableEffect(binding, host) {
        host.attach(binding)
        onDispose { host.detach(binding) }
    }
}

/** 楼中楼宿主内容；评论页与页面顶层共用同一份。 */
@Composable
internal fun CommentThreadSheetFor(runtime: CommentPageRuntime, layout: CommentScreenLayout, fullscreenProgress: State<Float>? = null) {
    val sessionState by key(runtime.session) { runtime.session.state.collectAsStateWithLifecycle() }
    val threadState = sessionState.thread
    val density = LocalDensity.current
    val statusTop = rememberStatusBarTop()
    // 动态详情这类无播放器沉浸页：楼中楼顶边只需避开状态栏并盖住原页顶栏，宽屏与居中列等宽。
    val immersiveDetailThread = layout.immersiveStatusBar && layout.bare && layout.threadPaneWidth == null
    val threadMinTopPx = when {
        layout.threadPaneWidth != null && layout.threadPlayerBottom != null -> with(density) { layout.threadPlayerBottom.toPx() }
        immersiveDetailThread -> with(density) { statusTop.toPx() }
        layout.bare -> with(density) { (statusTop + 56.dp).toPx() }
        else -> 0f
    }
    val sheetTarget = threadState.target
    if (sheetTarget != null && !layout.playerFullscreen) {
        CommentThreadSheet(
            thread = threadState,
            target = sheetTarget,
            viewport = CommentThreadViewport(
                focusRpid = threadState.focusRpid,
                minTopPx = threadMinTopPx,
                playerBottomDp = layout.threadPlayerBottom,
                paneWidth = layout.threadPaneWidth,
                centerContentWidth = immersiveDetailThread,
            ),
            navigation = CommentThreadNavigation(
                onToggleSort = runtime.session::toggleThreadSort,
                onLoadMore = runtime.session::loadMoreThread,
                onDismiss = runtime.session::dismissThread,
            ),
            runtime = runtime,
            flatList = layout.flatList,
            animationsEnabled = com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.animationsEnabled,
            fullscreenProgress = fullscreenProgress,
        )
    }
}
