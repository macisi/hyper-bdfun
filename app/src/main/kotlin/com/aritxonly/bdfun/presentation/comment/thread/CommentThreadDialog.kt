package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentThreadDialog(
    runtime: CommentPageRuntime,
    content: ThreadSheetContent, layout: ThreadSheetLayout, transient: CommentThreadPresentationStateHolder,
    listState: androidx.compose.foundation.lazy.LazyListState,
    playerCollapseConnection: androidx.compose.ui.input.nestedscroll.NestedScrollConnection,
    callbacks: ThreadSheetCallbacks,
    animationsEnabled: Boolean = true,
) {
    val render = CommentThreadRender(runtime, content, layout, transient, listState, playerCollapseConnection, callbacks)
    val fullscreen = LocalFullscreenCommentPanel.current
    CommentThreadPhotoHost(fullscreen, animationsEnabled) {
        if (fullscreen) {
            Box(Modifier.fillMaxSize()) {
                CommentThreadScrim(layout.progress)
                CommentThreadContent(render)
            }
        } else {
            // 页面内覆盖层：几何和原来的独立窗口逐值一致（顶边贴播放器底边、底边到屏幕底）。
            // 换成同层后 Tab 条 / 回复条才盖得住，面板也不会再比播放器慢一帧。
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val rect = rememberCommentThreadPanelRect(
                    layout = layout,
                    containerWidthPx = with(density) { maxWidth.roundToPx() },
                    containerHeightPx = with(density) { maxHeight.roundToPx() },
                )
                // 宽屏居中楼中楼时吞掉左右留白的点击与滚动，避免穿透到底层主评论列表。
                if (layout.centerContentWidth && layout.paneWidth == null) {
                    Box(
                        Modifier
                            .offset { IntOffset(0, rect.y) }
                            .size(width = maxWidth, height = with(density) { rect.height.toDp() })
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent().changes.forEach { it.consume() }
                                    }
                                }
                            },
                    )
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(rect.x, rect.y) }
                        .size(
                            width = with(density) { rect.width.toDp() },
                            height = with(density) { rect.height.toDp() },
                        )
                        .clipToBounds()
                        // 面板区域的空白点击不能再落到下面的评论列表：原来的窗口天然挡住，覆盖层要自己兜住。
                        .clickable(interactionSource = null, indication = null) {},
                ) {
                    CommentThreadScrim(layout.progress)
                    CommentThreadContent(render)
                }
            }
        }
    }
}

@Composable
private fun CommentThreadScrim(progress: Float) {
    val dim = MiuixTheme.colorScheme.windowDimming
    Box(Modifier.fillMaxSize().background(dim.copy(alpha = dim.alpha * progress.coerceIn(0f, 1f))))
}

@Composable
internal fun CommentThreadPhotoHost(fullscreen: Boolean, animationsEnabled: Boolean, content: @Composable () -> Unit) {
    val viewer = remember { PhotoViewerStateHolder() }
    if (fullscreen) {
        PhotoViewerRoot(animationsEnabled, state = viewer, content = content)
        return
    }

    CompositionLocalProvider(
        LocalPhotoViewer provides viewer,
        LocalPhotoViewerOrNull provides viewer,
        content = content,
    )
    // 大图仍单独放在铺满屏幕的窗口里：楼中楼面板本身不改变几何，
    // 查看器与主评论区一致（缩略图 bounds 本来就是屏幕坐标）。
    if (viewer.activeRequest != null) {
        Dialog(
            onDismissRequest = viewer::close,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnClickOutside = false,
            ),
        ) {
            ConfigureFullscreenViewerWindow()
            PhotoViewerRoot(animationsEnabled = animationsEnabled, state = viewer) {
                Box(Modifier.fillMaxSize())
            }
        }
    }
}

/** 全屏、无遮罩、无窗口动画：查看器自己负责背景与形变。 */
@Composable
private fun ConfigureFullscreenViewerWindow() {
    val view = androidx.compose.ui.platform.LocalView.current
    val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
    androidx.compose.runtime.SideEffect {
        window?.setDimAmount(0f)
        window?.setWindowAnimations(0)
        val lp = window?.attributes ?: return@SideEffect
        lp.gravity = android.view.Gravity.TOP or android.view.Gravity.START
        lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT
        lp.height = android.view.ViewGroup.LayoutParams.MATCH_PARENT
        lp.x = 0
        lp.y = 0
        window.attributes = lp
    }
}
