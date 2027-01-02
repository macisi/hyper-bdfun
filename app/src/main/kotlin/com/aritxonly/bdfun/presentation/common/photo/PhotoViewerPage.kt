package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.rememberCoilZoomState

/**
 * 单页图片查看器：底层渲染、分块瓦片解码（Subsampling）、双指缩放、双击、
 * 惯性甩动、90° 旋转和与 HorizontalPager 边缘翻页衔接均由 panpf/zoomimage 接管。
 *
 * 与 [PhotoMorphView] 的零闪烁交接：
 * - 首帧使用 [PhotoThumbCache] 的现成 BitmapPainter 作 placeholder/fallback 且禁用 crossfade；
 * - 初始保持 `readMode = null`（ContentScale.Fit），确保形变落位帧与覆盖层 100% 像素重合；
 * - 落位撤掉 [PhotoMorphView] 后，若判定为超长/超宽图，再平滑动画展开至宽铺满顶对齐 / 高铺满左对齐阅读模式。
 */
@Composable
internal fun PhotoViewerPage(
    url: String,
    request: PhotoViewerRequest,
    view: PhotoViewerTransitionState,
    index: Int,
    onDismiss: () -> Unit,
    onLongPress: (String, Offset) -> Unit,
) {
    val context = LocalContext.current
    val page = remember(url) { PhotoViewerPageState() }
    val zoomState = rememberCoilZoomState()
    val zoomable = zoomState.zoomable
    val preview = remember(url) {
        PhotoThumbCache.get(url) ?: view.morphParams?.bitmap?.takeIf { index == request.index && !view.closing }
    }
    val previewPainter = remember(preview) { preview?.let { BitmapPainter(it.asImageBitmap()) } }
    val current = view.pageIndex == index
    val loadDetail = if (index == request.index) view.chromeReady else (current || page.visited)
    val detailRequest = remember(context, url) {
        ImageRequest.Builder(context)
            .data(url)
            .crossfade(false)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    LaunchedEffect(current, zoomable) {
        if (!current) return@LaunchedEffect
        page.visited = true
        snapshotFlow {
            val min = zoomable.minScale
            if (min > 0.001f) (zoomable.transform.scaleX / min).coerceAtLeast(1f) else 1f
        }.collect { view.zoom = it }
    }

    LaunchedEffect(current, view.rotationQuarter, zoomable) {
        if (!current) return@LaunchedEffect
        val target = ((view.rotationQuarter % 4) + 4) % 4 * 90
        if (zoomable.transform.rotation.toInt() != target) {
            zoomable.rotate(target)
        }
    }

    BindPhotoZoomReadMode(url, view, page, zoomable)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = view.dragY
                val backScale = 1f - 0.12f * view.backProgress.coerceIn(0f, 1f)
                scaleX = backScale
                scaleY = backScale
            },
    ) {
        if (loadDetail) {
            CoilZoomAsyncImage(
                model = detailRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                placeholder = previewPainter,
                fallback = previewPainter,
                contentScale = ContentScale.Fit,
                zoomState = zoomState,
                scrollBar = null,
                onTap = { onDismiss() },
                onLongPress = { offset -> onLongPress(url, offset) },
            )
        } else if (previewPainter != null) {
            // 形变落位前仅展示已缓存缩略图，避免向 Coil 传入 null model 触发 NullRequestDataException 日志噪音。
            Image(
                painter = previewPainter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

/** 落位撤掉覆盖层后，对超长/超宽图平滑动画展开至宽铺满顶对齐 / 高铺满左对齐阅读模式。 */
@Composable
private fun BindPhotoZoomReadMode(
    url: String,
    view: PhotoViewerTransitionState,
    page: PhotoViewerPageState,
    zoomable: com.github.panpf.zoomimage.compose.zoom.ZoomableState,
) {
    LaunchedEffect(
        url,
        view.settled,
        view.morphCovering,
        view.closing,
        zoomable.containerSize,
        zoomable.contentSize,
    ) {
        if (!view.settled || view.morphCovering || view.closing || page.readModeApplied) return@LaunchedEffect
        val content = zoomable.contentSize
        val container = zoomable.containerSize
        if (content.width <= 0 || content.height <= 0 || container.width <= 0 || container.height <= 0) {
            return@LaunchedEffect
        }
        page.readModeApplied = true
        if (zoomable.transform.rotation.toInt() != 0) return@LaunchedEffect
        if (zoomable.minScale > 0.001f && zoomable.transform.scaleX > zoomable.minScale * 1.02f) {
            return@LaunchedEffect
        }
        val target = longImageReadModeTarget(
            contentWidth = content.width,
            contentHeight = content.height,
            containerWidth = container.width,
            containerHeight = container.height,
        ) ?: return@LaunchedEffect
        zoomable.locate(
            contentPoint = Offset(target.focusX, target.focusY),
            targetScale = target.targetScale,
            animated = view.animationsEnabled,
        )
    }
}
