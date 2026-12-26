package com.aritxonly.bdfun.ui

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize

/**
 * 一次打开/关闭过程中的全部瞬时状态。
 *
 * 入场/退场由 [PhotoMorphView] 的单个 ValueAnimator 驱动；[morphProgress] 用普通字段
 * 记录实时进度以支持中途打断反向衔接，[progress] 仅在起止落位更新，避免每帧触发 Compose 重组。
 */
internal class PhotoViewerTransitionState {
    var animationsEnabled by mutableStateOf(true)
    var displayed by mutableStateOf<PhotoViewerRequest?>(null)
    var settled by mutableStateOf(false)
    var chromeReady by mutableStateOf(false)
    /** 正在播退场：Compose 查看器要留到形变层画出第一帧。 */
    var closing by mutableStateOf(false)
    /** 形变层是否已经真正绘制过内容。 */
    var morphDrawn by mutableStateOf(false)
    var pageIndex by mutableIntStateOf(0)
    /** 动画期间的实时进度（非 Compose State，避免每帧唤醒 Recomposer）。 */
    var morphProgress: Float = 0f
    val progress = mutableFloatStateOf(0f)
    var dragY by mutableFloatStateOf(0f)
    var backProgress by mutableFloatStateOf(0f)
    var zoom by mutableFloatStateOf(1f)
    var informationVisible by mutableStateOf(true)
    var footerExpandedOnOpen by mutableStateOf(true)
    var size by mutableStateOf(IntSize.Zero)
    var menuVisible by mutableStateOf(false)
    /** 用户手动旋转的第几个 90°：图片查看器不再跟随传感器转向，只认这个值。 */
    var rotationQuarter by mutableIntStateOf(0)
    var rotation: State<Float> by mutableStateOf(mutableFloatStateOf(0f))
    var morphParams by mutableStateOf<PhotoMorphParams?>(null)
    /** 缩略图继续盖在查看器上，直到原图/缩略图真正画出来，避免中间闪一帧空。 */
    var morphCovering by mutableStateOf(false)

    val dismissProgress: Float
        get() = maxOf(photoDismissProgress(dragY, size.height.toFloat()), backProgress)

    fun onMorphProgress(value: Float) {
        morphProgress = value.coerceIn(0f, 1f)
        if (!morphDrawn) morphDrawn = true
    }

    fun morphStartFrom(open: Boolean): Float = if (open) 0f else morphProgress

    /** 打开/关闭一次结束后复位手势态，避免下一次打开沿用上次的位移和缩放。 */
    fun resetTransient() {
        dragY = 0f
        backProgress = 0f
        zoom = 1f
        informationVisible = footerExpandedOnOpen
        menuVisible = false
        rotationQuarter = 0
        closing = false
        morphDrawn = false
        chromeReady = false
    }

    fun startMorph(
        request: PhotoViewerRequest,
        index: Int,
        open: Boolean,
        durationMs: Long,
    ): PhotoMorphParams? {
        val bitmap = PhotoThumbCache.get(request.images.getOrNull(index).orEmpty())
        val origin = request.originFor(index)
        if (bitmap == null || origin == null || origin.isEmpty || durationMs <= 0L) {
            // 没有缩略图缓存时退回直接显示，至少不要空白或卡在半空。
            morphParams = null
            morphCovering = false
            settled = true
            morphProgress = if (open) 1f else 0f
            progress.floatValue = morphProgress
            if (open) {
                chromeReady = true
            } else {
                displayed = null
                resetTransient()
            }
            return null
        }
        val params = PhotoMorphParams(
            bitmap = bitmap,
            origin = origin.toAndroidRect(),
            radius = request.originRadiusPx,
            open = open,
            duration = durationMs,
            startFrom = morphStartFrom(open),
            // 关闭时把当前拖动位移交给缩略图动画，避免从手指位置跳回屏幕中心再缩回。
            dragOffsetY = if (open) 0f else dragY,
            // 拖动时黑底已经变淡，关闭动画接着这个透明度走，否则会先闪回全黑。
            startDim = if (open) 1f else 1f - dismissProgress,
            visibleClip = request.originClipFor(index)?.takeIf { !it.isEmpty }?.toAndroidRect(),
        )
        morphCovering = true
        morphParams = params
        return params
    }
}

private fun androidx.compose.ui.geometry.Rect.toAndroidRect(): Rect =
    Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())

internal data class PhotoMorphParams(
    val bitmap: Bitmap,
    val origin: Rect,
    val radius: Float,
    val open: Boolean,
    val duration: Long,
    val startFrom: Float,
    val dragOffsetY: Float = 0f,
    val startDim: Float = 1f,
    val visibleClip: Rect? = null,
)
