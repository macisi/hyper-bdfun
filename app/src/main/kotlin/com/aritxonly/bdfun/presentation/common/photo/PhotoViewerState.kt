package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import android.view.View
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot

internal class PhotoViewerSource(val owner: View, val locals: CompositionLocalContext)

/** 缩略图的未裁剪完整矩形 + 被滚动视口裁切后的可见矩形。 */
@Immutable
internal data class PhotoOrigin(
    val bounds: Rect,
    val visibleBounds: Rect? = null,
) {
    fun translate(offset: Offset): PhotoOrigin = PhotoOrigin(
        bounds = bounds.translate(offset),
        visibleBounds = visibleBounds?.translate(offset),
    )
}

internal fun LayoutCoordinates.toPhotoOrigin(): PhotoOrigin? {
    if (!isAttached) return null
    val pos = positionInRoot()
    val full = Rect(pos.x, pos.y, pos.x + size.width.toFloat(), pos.y + size.height.toFloat())
    val visible = boundsInRoot()
    val clipped = !visible.isEmpty && (
        kotlin.math.abs(visible.left - full.left) > 1f ||
            kotlin.math.abs(visible.top - full.top) > 1f ||
            kotlin.math.abs(visible.right - full.right) > 1f ||
            kotlin.math.abs(visible.bottom - full.bottom) > 1f
        )
    return PhotoOrigin(bounds = full, visibleBounds = if (clipped) visible else null)
}

/** 当前正被形变层/查看器接管的原缩略图键，在 graphicsLayer 中读取以零重组隐藏原图。 */
@Immutable
internal data class HiddenPhotoThumb(
    val images: List<String>,
    val url: String,
)

@Composable
internal fun rememberPhotoViewerSource(): PhotoViewerSource {
    val owner = LocalView.current
    val locals = currentCompositionLocalContext
    return remember(owner, locals) { PhotoViewerSource(owner, locals) }
}

/**
 * 一次「打开大图」的请求。
 *
 * origin 是缩略图在根布局里的未裁剪矩形，用来做共享元素入场：p=0 时图片停在这个矩形上，
 * p=1 时铺满全屏。若缩略图被滚动视口部分裁切，originClip 记录实际可见范围。
 */
@Immutable
internal data class PhotoViewerRequest(
    val source: PhotoViewerSource,
    val images: List<String>,
    val index: Int,
    val origin: Rect? = null,
    val originRadiusPx: Float = 0f,
    /** 每张图自己的缩略图未裁剪矩形（与 images 同序）；缺省的那张没有共享元素起点。 */
    val origins: List<Rect?> = emptyList(),
    /** 底部的操作区由发起方提供，宿主不需要知道这里是动态还是评论。 */
    val footer: (@Composable (expanded: Boolean, animationsEnabled: Boolean, toggle: () -> Unit) -> Unit)? = null,
    val imageAspectRatios: Map<String, Double?> = emptyMap(),
    /** 打开时底部动态信息面板是否默认展开。 */
    val footerExpandedOnOpen: Boolean = true,
    /** 当前被点击缩略图的可见裁剪框（未裁切时为 null）。 */
    val originClip: Rect? = null,
    /** 每张图自己的可见裁剪框（与 images 同序）。 */
    val originClips: List<Rect?> = emptyList(),
) {
    /** 当前页的收拢目标：优先用它自己的缩略图，没有才退回点开那张的起点。 */
    fun originFor(page: Int): Rect? =
        origins.getOrNull(page) ?: if (page == index) origin else null

    /** 当前页的可见裁剪框：优先用它自己的裁剪框，没有才退回点开那张的裁剪框。 */
    fun originClipFor(page: Int): Rect? =
        originClips.getOrNull(page) ?: if (page == index) originClip else null
}

/**
 * 图片查看器的页面级状态。
 *
 * 只在 request 变化时驱动动画；入场/退场的进度由 [PhotoViewerRoot] 自己持有，
 * 因为它是纯展示状态，页面不需要知道。
 */
internal class PhotoViewerStateHolder {
    var request by mutableStateOf<PhotoViewerRequest?>(null)
        private set

    var hiddenThumb by mutableStateOf<HiddenPhotoThumb?>(null)
        internal set

    fun open(
        source: PhotoViewerSource,
        images: List<String>,
        index: Int,
        origin: Rect? = null,
        originRadiusPx: Float = 0f,
        origins: List<Rect?> = emptyList(),
        footer: (@Composable (expanded: Boolean, animationsEnabled: Boolean, toggle: () -> Unit) -> Unit)? = null,
        imageAspectRatios: Map<String, Double?> = emptyMap(),
        footerExpandedOnOpen: Boolean = true,
        originClip: Rect? = null,
        originClips: List<Rect?> = emptyList(),
    ) {
        if (images.isEmpty()) return
        request = PhotoViewerRequest(
            source = source,
            images = images,
            index = index.coerceIn(0, images.lastIndex),
            origin = origin,
            originRadiusPx = originRadiusPx,
            origins = origins,
            footer = footer,
            imageAspectRatios = imageAspectRatios,
            footerExpandedOnOpen = footerExpandedOnOpen,
            originClip = originClip,
            originClips = originClips,
        )
    }

    fun close() {
        request = null
    }
}

internal val LocalPhotoViewer = staticCompositionLocalOf<PhotoViewerStateHolder> {
    error("图片查看器必须放在 PhotoViewerRoot 里面")
}

internal val LocalPhotoViewerOrNull = staticCompositionLocalOf<PhotoViewerStateHolder?> { null }
