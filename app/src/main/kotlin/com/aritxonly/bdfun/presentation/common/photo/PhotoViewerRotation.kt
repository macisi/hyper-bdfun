package com.aritxonly.bdfun.ui

/**
 * 超长/超宽图的阅读模式目标（宽铺满顶对齐 / 高铺满左对齐）。
 * 同向比例阈值取 2.0f（覆盖 19.5:9 屏幕上 1:5 等常见长截图），
 * 以便在 PhotoMorphView 形变落位后先保持 Fit 像素重合，再平滑动画展开进入阅读模式。
 */
internal data class PhotoReadModeTarget(
    val targetScale: Float,
    val focusX: Float,
    val focusY: Float,
)

internal fun longImageReadModeTarget(
    contentWidth: Int,
    contentHeight: Int,
    containerWidth: Int,
    containerHeight: Int,
    sameDirectionMultiple: Float = 2.0f,
    notSameDirectionMultiple: Float = 5.0f,
): PhotoReadModeTarget? {
    if (contentWidth <= 0 || contentHeight <= 0 || containerWidth <= 0 || containerHeight <= 0) return null
    val contentAspect = contentWidth.toFloat() / contentHeight
    val containerAspect = containerWidth.toFloat() / containerHeight
    if (contentAspect < containerAspect) {
        val multiple = containerAspect / contentAspect
        val sameDir = contentHeight > contentWidth && containerHeight > containerWidth
        val threshold = if (sameDir) sameDirectionMultiple else notSameDirectionMultiple
        if (multiple >= threshold) {
            return PhotoReadModeTarget(
                targetScale = containerWidth.toFloat() / contentWidth.toFloat(),
                focusX = contentWidth / 2f,
                focusY = 0f,
            )
        }
    } else if (contentAspect > containerAspect) {
        val multiple = contentAspect / containerAspect
        val sameDir = contentWidth > contentHeight && containerWidth > containerHeight
        val threshold = if (sameDir) sameDirectionMultiple else notSameDirectionMultiple
        if (multiple >= threshold) {
            return PhotoReadModeTarget(
                targetScale = containerHeight.toFloat() / contentHeight.toFloat(),
                focusX = 0f,
                focusY = contentHeight / 2f,
            )
        }
    }
    return null
}
