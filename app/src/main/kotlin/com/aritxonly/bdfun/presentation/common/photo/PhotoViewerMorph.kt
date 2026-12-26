package com.aritxonly.bdfun.ui

/**
 * 一帧「比例展开」的结果。
 *
 * 和单纯缩放不同，这里把两件事分开：
 * - clip 矩形：从缩略图矩形插值到全屏里图片的实际矩形；
 * - imageScale：从「铺满缩略图框」的裁切倍率插值到 1（完整可见）。
 *
 * p=0 时，图片被放大到刚好铺满缩略图框，再裁掉框外的部分——画面和卡片上看到的
 * Crop 完全一致；p=1 时倍率为 1、裁剪框就是图片矩形，完整图可见。中间过程中
 * 被裁掉的内容会自然展开，不会变形（倍率始终是等比的）。
 */
internal data class PhotoMorphFrame(
    val clipLeft: Float,
    val clipTop: Float,
    val clipWidth: Float,
    val clipHeight: Float,
    val imageWidth: Float,
    val imageHeight: Float,
    val imageCenterX: Float,
    val imageCenterY: Float,
    val imageScale: Float,
    val cornerRadius: Float,
)

internal data class PhotoMorphRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

internal fun photoMorphFrame(
    progress: Float,
    originX: Float,
    originY: Float,
    originWidth: Float,
    originHeight: Float,
    screenWidth: Float,
    screenHeight: Float,
    imageAspect: Float,
    originRadius: Float,
): PhotoMorphFrame = photoMorphFrame(
    progress = progress,
    origin = PhotoMorphRect(originX, originY, originX + originWidth, originY + originHeight),
    screenWidth = screenWidth,
    screenHeight = screenHeight,
    imageAspect = imageAspect,
    originRadius = originRadius,
    visibleClip = null,
)

/**
 * 支持「未裁剪图框」与「可见裁剪框」分离：
 * - 图片缩放倍率与中心始终基于未裁剪的 [origin] 计算，避免部分露出滚动视口的图片在首帧比例跳变；
 * - 裁剪框则从 [visibleClip]（若为空则退回 [origin]）平滑插值到全屏图片矩形。
 */
internal fun photoMorphFrame(
    progress: Float,
    origin: PhotoMorphRect,
    screenWidth: Float,
    screenHeight: Float,
    imageAspect: Float,
    originRadius: Float,
    visibleClip: PhotoMorphRect? = null,
): PhotoMorphFrame {
    val p = progress.coerceIn(0f, 1f)
    val aspect = if (imageAspect > 0.01f) imageAspect else screenWidth / screenHeight
    // 全屏里图片的实际矩形（Contain）
    val imageWidth = if (screenWidth / screenHeight > aspect) screenHeight * aspect else screenWidth
    val imageHeight = imageWidth / aspect
    val imageLeft = (screenWidth - imageWidth) / 2f
    val imageTop = (screenHeight - imageHeight) / 2f
    val imageRight = imageLeft + imageWidth
    val imageBottom = imageTop + imageHeight

    val useOriginFallback = origin.width <= 1f || origin.height <= 1f
    val startLeft = if (useOriginFallback) 0f else origin.left
    val startTop = if (useOriginFallback) 0f else origin.top
    val startWidth = if (useOriginFallback) screenWidth else origin.width
    val startHeight = if (useOriginFallback) screenHeight else origin.height
    val startRight = startLeft + startWidth
    val startBottom = startTop + startHeight

    val startCenterX = startLeft + startWidth / 2f
    val startCenterY = startTop + startHeight / 2f
    val endCenterX = imageLeft + imageWidth / 2f
    val endCenterY = imageTop + imageHeight / 2f

    // p=0 需要铺满缩略图未裁剪框，取两个方向里更大的那个倍率
    val coverScale = maxOf(startWidth / imageWidth, startHeight / imageHeight)
    val scale = coverScale + (1f - coverScale) * p

    val centerX = startCenterX + (endCenterX - startCenterX) * p
    val centerY = startCenterY + (endCenterY - startCenterY) * p

    val clip = visibleClip?.takeIf { it.width > 1f && it.height > 1f }
    val clipStartLeft = clip?.left ?: startLeft
    val clipStartTop = clip?.top ?: startTop
    val clipStartRight = clip?.right ?: startRight
    val clipStartBottom = clip?.bottom ?: startBottom

    val clipLeft = clipStartLeft + (imageLeft - clipStartLeft) * p
    val clipTop = clipStartTop + (imageTop - clipStartTop) * p
    val clipRight = clipStartRight + (imageRight - clipStartRight) * p
    val clipBottom = clipStartBottom + (imageBottom - clipStartBottom) * p

    return PhotoMorphFrame(
        clipLeft = clipLeft,
        clipTop = clipTop,
        clipWidth = (clipRight - clipLeft).coerceAtLeast(0f),
        clipHeight = (clipBottom - clipTop).coerceAtLeast(0f),
        imageWidth = imageWidth,
        imageHeight = imageHeight,
        imageCenterX = centerX,
        imageCenterY = centerY,
        imageScale = scale,
        cornerRadius = (originRadius * (1f - p)).coerceAtLeast(0f),
    )
}
