package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.aritxonly.teakui.material.LocalTeakBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/**
 * 当前窗口内的图片查看器宿主。
 *
 * 和 Telegram 的 PhotoViewer 一样直接画在窗口最上层，不创建 Dialog；入场/退场用
 * 列表里的位图负责形变，控件与高清请求独立启动，动画落位后再组合分页。
 *
 * 楼中楼这类独立 Dialog 会在自己的内容里再包一层本宿主，查看器画在弹窗自己的窗口里。
 */
@Composable
internal fun PhotoViewerRoot(
    animationsEnabled: Boolean,
    state: PhotoViewerStateHolder = remember { PhotoViewerStateHolder() },
    content: @Composable () -> Unit,
) {
    val view = remember { PhotoViewerTransitionState() }
    view.animationsEnabled = animationsEnabled
    val openDurationMs = if (animationsEnabled) PhotoViewerMotion.OpenDurationMs else 0L
    val closeDurationMs = if (animationsEnabled) PhotoViewerMotion.CloseDurationMs else 0L
    val viewerBackdrop = rememberLayerBackdrop {
        drawRect(androidx.compose.ui.graphics.Color.Black)
        drawContent()
    }

    // 查看器状态只在 Host 里读取：打开大图时只重组 Host，不带着整页 content() 一起重组。
    // 这是首次打开卡顿里最容易被忽略的一块：页面越大，宿主重组越贵。
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { view.size = it },
    ) {
        // 不再对整棵底层页面套逐帧 scale graphicsLayer；
        // 当全屏黑底查看器完全落位且未开始拖动/关闭时，将底层透明度置 0 让 RenderThread 跳过合成。
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = if (view.settled && !view.closing && !view.morphCovering && view.dismissProgress <= 0f) 0f else 1f
            },
        ) {
            CompositionLocalProvider(
                LocalPhotoViewer provides state,
                LocalPhotoViewerOrNull provides state,
            ) { content() }
        }
        PhotoViewerHost(state, view, openDurationMs, closeDurationMs, viewerBackdrop)
    }
}

@Composable
internal fun WithPhotoSourceLocals(
    request: PhotoViewerRequest,
    content: @Composable () -> Unit,
) {
    // 缩略图所在的页面拥有主题、材质和页脚依赖。独立 Dialog 保留自己的 View、焦点和窗口坐标。
    val source = request.source
    if (source.owner === LocalView.current) {
        CompositionLocalProvider(source.locals) { content() }
    } else {
        content()
    }
}

private fun findPhotoOverlayHost(view: android.view.View): android.view.ViewGroup? =
    view.rootView?.findViewById<android.view.ViewGroup>(android.R.id.content)
        ?: generateSequence(view.parent) { it.parent }
            .filterIsInstance<android.view.ViewGroup>()
            .firstOrNull { it !is androidx.compose.ui.platform.AbstractComposeView }

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PhotoViewerHost(
    state: PhotoViewerStateHolder,
    view: PhotoViewerTransitionState,
    openDurationMs: Long,
    closeDurationMs: Long,
    viewerBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
) {
    // 提前挂在窗口 ContentFrameLayout 最上层（跳过 AbstractComposeView，避免抛 UnsupportedOperationException）：
    // 空闲时 INVISIBLE（0 绘制、0 触摸、0 无障碍遮挡），打开/结束只切 visibility，不再触发 AndroidView 重排。
    val morphView = rememberPhotoMorphView(state, view)
    val localView = LocalView.current
    val overlayHost = remember(localView) { findPhotoOverlayHost(localView) }
    if (overlayHost != null) {
        androidx.compose.runtime.DisposableEffect(overlayHost, morphView) {
            (morphView.parent as? android.view.ViewGroup)?.removeView(morphView)
            val lp = android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            )
            overlayHost.addView(morphView, lp)
            onDispose {
                morphView.cancel()
                state.hiddenThumb = null
                // Dialog.dismiss() 时 ContentFrameLayout 正在遍历 mChildren 执行
                // dispatchDetachedFromWindow()，若在子 ComposeView 的 onDispose 里同步
                // removeView 会把后续兄弟槽位置 null 引发 NPE；延后到当前主线程栈退出后再摘除。
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (morphView.parent === overlayHost) overlayHost.removeView(morphView)
                }
            }
        }
    }
    PhotoViewerMorphEffect(state, view, morphView, openDurationMs, closeDurationMs)
    val request = view.displayed
    val morphActive = request != null && view.morphParams != null && (!view.settled || view.morphCovering)
    if (request != null) {
        BindPhotoViewerPredictiveBack(view, state::close)
        if (!view.settled && !view.closing) {
            Box(Modifier.fillMaxSize().pointerInput(state) {
                detectTapGestures { state.close() }
            })
        }
        key(request) {
            if (view.settled || (view.closing && !view.morphDrawn)) {
                BindPhotoRotation(view)
                val primary = if (view.chromeReady) rememberOpeningPhoto(request, view.size) else null
                // 落位层不包 WithPhotoSourceLocals（避免合并 40+ 个 CompositionLocal 拖慢落位帧）；
                // 仅在延后挂载的 Chrome 和长按菜单中注入源页面 Locals。
                PhotoViewerSettledLayer(request, view, state, viewerBackdrop, primary)
            }
            PhotoMorphCoverEffect(view, morphView)
        }
    }
    if (overlayHost == null) {
        AndroidView(
            factory = { morphView },
            modifier = if (morphActive) Modifier.fillMaxSize() else Modifier.size(1.dp).graphicsLayer { alpha = 0f },
        )
    }
    if (request != null && view.chromeReady && !view.closing) {
        WithPhotoSourceLocals(request) {
            PhotoViewerChrome(request, view, state::close)
        }
    }
}

@Composable
private fun rememberPhotoMorphView(
    state: PhotoViewerStateHolder,
    view: PhotoViewerTransitionState,
): PhotoMorphView {
    val context = LocalContext.current
    return remember(context) {
        PhotoMorphView(context).apply {
            onProgress = {
                // 形变层真正画出第一帧后，才允许撤掉下面的 Compose 查看器，避免中间露一帧页面。
                // 不再逐帧回写 Compose MutableFloatState，避免动画期间每帧唤醒 Recomposer。
                view.onMorphProgress(it)
            }
            onFinished = {
                if (view.closing) {
                    clearImage()
                    state.hiddenThumb = null
                    view.displayed = null
                    view.morphProgress = 0f
                    view.progress.floatValue = 0f
                    view.morphParams = null
                    view.morphCovering = false
                    view.closing = false
                    view.morphDrawn = false
                    view.resetTransient()
                } else {
                    view.settled = true
                    view.morphProgress = 1f
                    view.progress.floatValue = 1f
                    view.closing = false
                }
            }
        }
    }
}

@Composable
private fun BindPhotoRotation(view: PhotoViewerTransitionState) {
    val rotation = remember(view.pageIndex) { Animatable(0f) }
    val quarter = view.rotationQuarter
    LaunchedEffect(rotation, quarter, view.animationsEnabled) {
        val target = quarter * 90f
        if (view.animationsEnabled) rotation.animateTo(target, tween(220))
        else rotation.snapTo(target)
    }
    val rotationState = remember(rotation) { rotation.asState() }
    androidx.compose.runtime.SideEffect { view.rotation = rotationState }
}

/** 监听打开/关闭请求并在同一帧直接启动 morphView，避免多跳一次 LaunchedEffect 产生空转延迟。 */
@Composable
private fun PhotoViewerMorphEffect(
    state: PhotoViewerStateHolder,
    view: PhotoViewerTransitionState,
    morphView: PhotoMorphView,
    openDurationMs: Long,
    closeDurationMs: Long,
) {
    val incoming = state.request
    LaunchedEffect(incoming) {
        val request = incoming
        val current = view.displayed
        when {
            request != null && request !== current -> {
                // 上一次拖动关闭可能留下位移/缩放；不重置会让再次打开时位置和背景都不对。
                view.footerExpandedOnOpen = request.footerExpandedOnOpen
                view.resetTransient()
                view.closing = false
                view.morphDrawn = false
                view.displayed = request
                view.pageIndex = request.index
                view.settled = false
                view.chromeReady = false
                view.morphProgress = 0f
                view.progress.floatValue = 0f
                val params = view.startMorph(request, request.index, open = true, openDurationMs)
                if (params != null) {
                    state.hiddenThumb = HiddenPhotoThumb(request.images, request.images[request.index])
                    morphView.start(
                        params.bitmap,
                        params.origin,
                        params.radius,
                        params.open,
                        startFrom = params.startFrom,
                        durationMs = params.duration,
                        dragOffsetY = params.dragOffsetY,
                        startDim = params.startDim,
                        visibleClip = params.visibleClip,
                    )
                } else {
                    state.hiddenThumb = null
                    morphView.cancel()
                }
            }
            request == null && current != null -> {
                view.settled = false
                view.chromeReady = false
                // 退出时先保留 Compose 查看器，等形变层画出第一帧再撤；
                // 否则 AndroidView 重新布局的那一两帧会先露出底层页面，看起来就是闪一下。
                view.closing = true
                view.morphDrawn = false
                // 查看器退出时菜单不能继续挂在自己的录制层上：先撤掉菜单与背板录制，
                // 再走形变回落，否则会看到一帧没有采样源的玻璃面板（闪一下）。
                view.menuVisible = false
                val params = view.startMorph(current, view.pageIndex, open = false, closeDurationMs)
                if (params != null) {
                    current.images.getOrNull(view.pageIndex)?.let { url ->
                        state.hiddenThumb = HiddenPhotoThumb(current.images, url)
                    }
                    morphView.start(
                        params.bitmap,
                        params.origin,
                        params.radius,
                        params.open,
                        startFrom = params.startFrom,
                        durationMs = params.duration,
                        dragOffsetY = params.dragOffsetY,
                        startDim = params.startDim,
                        visibleClip = params.visibleClip,
                    )
                } else {
                    state.hiddenThumb = null
                    morphView.cancel()
                }
            }
        }
    }
}

/** Compose 用同一张预览图接住形变层后，直接撤掉覆盖层（免去 84ms 离屏双层淡出），再下一帧挂载顶底栏。 */
@Composable
private fun PhotoMorphCoverEffect(view: PhotoViewerTransitionState, morphView: PhotoMorphView) {
    LaunchedEffect(view.settled, view.morphCovering) {
        if (!view.settled) return@LaunchedEffect
        withFrameNanos { }
        if (view.morphCovering) {
            view.morphCovering = false
            view.morphParams = null
            morphView.clearImage()
        }
        withFrameNanos { }
        view.chromeReady = true
    }
}

@Composable
private fun PhotoViewerSettledLayer(
    request: PhotoViewerRequest,
    view: PhotoViewerTransitionState,
    state: PhotoViewerStateHolder,
    viewerBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
    primary: coil3.compose.AsyncImagePainter?,
) {
    // 和 Telegram 一样画在同一个窗口里；楼中楼有自己的宿主层。
    CompositionLocalProvider(LocalTeakBackdrop provides viewerBackdrop) {
        Box(
            Modifier.fillMaxSize().then(
                if (view.menuVisible) Modifier.layerBackdrop(viewerBackdrop) else Modifier,
            ),
        ) {
            PhotoViewerOverlay(
                request = request,
                view = view,
                onDismiss = state::close,
                primary = primary,
                onPageChanged = {
                    if (view.pageIndex != it) {
                        view.pageIndex = it
                        view.rotationQuarter = 0
                        request.images.getOrNull(it)?.let { url ->
                            state.hiddenThumb = HiddenPhotoThumb(request.images, url)
                        }
                    }
                },
            )
        }
    }
}
