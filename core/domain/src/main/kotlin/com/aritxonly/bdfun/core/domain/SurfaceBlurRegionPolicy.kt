package com.aritxonly.bdfun.core.domain

import kotlin.math.roundToInt

/** 窗口坐标系下的矩形区域（单位 px）。 */
data class WindowBoundsRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

/** 浮层四角圆角半径（单位 px，顺时针：左上、右上、右下、左下）。 */
data class BlurCornerRadiiPx(
    val topStart: Float,
    val topEnd: Float,
    val bottomEnd: Float,
    val bottomStart: Float,
) {
    companion object {
        fun uniform(radiusPx: Float): BlurCornerRadiiPx =
            BlurCornerRadiiPx(radiusPx, radiusPx, radiusPx, radiusPx)
    }
}

/** 上层 Compose 浮层向播放器 SurfaceView 注册的模糊区域请求（窗口坐标）。 */
data class WindowOverlayBlurRequest(
    val overlayInWindow: WindowBoundsRect,
    val corners: BlurCornerRadiiPx,
    val blurRadiusPx: Float,
    val alpha: Float = 1f,
)

/** 投影到 SurfaceView 自身本地坐标系后的硬件模糊区域描述。 */
data class SurfaceBlurRegionSpec(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val topStartRadiusPx: Float,
    val topEndRadiusPx: Float,
    val bottomEndRadiusPx: Float,
    val bottomStartRadiusPx: Float,
    val blurRadiusPx: Float,
    val alpha: Float = 1f,
) {
    fun toEightFloatRadii(): FloatArray = floatArrayOf(
        topStartRadiusPx, topStartRadiusPx,
        topEndRadiusPx, topEndRadiusPx,
        bottomEndRadiusPx, bottomEndRadiusPx,
        bottomStartRadiusPx, bottomStartRadiusPx,
    )
}

private const val MIN_REGION_EXTENT_PX = 2f
private const val MIN_BLUR_RADIUS_PX = 0.5f
private const val MIN_ALPHA = 0.01f

/**
 * 将窗口坐标系下的浮层模糊请求投影到视频 SurfaceView 本地坐标系，
 * 裁剪交集并做亚像素量化，避免微幅滚动/重排引起 SurfaceFlinger 无意义重提交。
 */
fun projectToSurfaceBlurRegion(
    request: WindowOverlayBlurRequest,
    surfaceInWindow: WindowBoundsRect,
): SurfaceBlurRegionSpec? {
    if (surfaceInWindow.width <= 0f || surfaceInWindow.height <= 0f) return null
    val blurRadius = request.blurRadiusPx
    val alpha = request.alpha.coerceIn(0f, 1f)
    if (!blurRadius.isFinite() || blurRadius <= MIN_BLUR_RADIUS_PX) return null
    if (!alpha.isFinite() || alpha <= MIN_ALPHA) return null

    val overlay = request.overlayInWindow
    val localLeft = (overlay.left - surfaceInWindow.left).coerceIn(0f, surfaceInWindow.width)
    val localTop = (overlay.top - surfaceInWindow.top).coerceIn(0f, surfaceInWindow.height)
    val localRight = (overlay.right - surfaceInWindow.left).coerceIn(0f, surfaceInWindow.width)
    val localBottom = (overlay.bottom - surfaceInWindow.top).coerceIn(0f, surfaceInWindow.height)

    val qLeft = quantizeStep(localLeft, 0.5f)
    val qTop = quantizeStep(localTop, 0.5f)
    val qRight = quantizeStep(localRight, 0.5f)
    val qBottom = quantizeStep(localBottom, 0.5f)
    val width = qRight - qLeft
    val height = qBottom - qTop
    if (width < MIN_REGION_EXTENT_PX || height < MIN_REGION_EXTENT_PX) return null

    val maxCorner = minOf(width, height) / 2f
    val topStart = quantizeStep(request.corners.topStart, 0.5f).coerceIn(0f, maxCorner)
    val topEnd = quantizeStep(request.corners.topEnd, 0.5f).coerceIn(0f, maxCorner)
    val bottomEnd = quantizeStep(request.corners.bottomEnd, 0.5f).coerceIn(0f, maxCorner)
    val bottomStart = quantizeStep(request.corners.bottomStart, 0.5f).coerceIn(0f, maxCorner)

    return SurfaceBlurRegionSpec(
        left = qLeft,
        top = qTop,
        right = qRight,
        bottom = qBottom,
        topStartRadiusPx = topStart,
        topEndRadiusPx = topEnd,
        bottomEndRadiusPx = bottomEnd,
        bottomStartRadiusPx = bottomStart,
        blurRadiusPx = quantizeStep(blurRadius, 0.5f),
        alpha = quantizeStep(alpha, 0.02f).coerceIn(0f, 1f),
    )
}

fun projectAllToSurfaceBlurRegions(
    requests: List<WindowOverlayBlurRequest>,
    surfaceInWindow: WindowBoundsRect,
): List<SurfaceBlurRegionSpec> {
    if (requests.isEmpty()) return emptyList()
    return requests.mapNotNull { projectToSurfaceBlurRegion(it, surfaceInWindow) }
}

private fun quantizeStep(value: Float, step: Float): Float {
    if (!value.isFinite() || step <= 0f) return 0f
    return (value / step).roundToInt() * step
}
