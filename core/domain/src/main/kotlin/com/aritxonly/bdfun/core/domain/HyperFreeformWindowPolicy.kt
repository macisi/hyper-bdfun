package com.aritxonly.bdfun.core.domain

enum class VideoWindowDisplayMode {
    Standard,
    FreeformCompact,
    FreeformMini,
    PictureInPicture,
    ;

    val isFreeformCanvas: Boolean
        get() = this == FreeformCompact || this == FreeformMini
}

/**
 * HyperOS 4 自由小窗 / 迷你小窗判定：
 * 处于系统多窗口模式且窗口高度 < 360dp 或宽度 < 320dp 时，自动收起顶栏/简介/评论区，
 * 进入纯净无边框视频画布 + 极简悬浮覆盖层。
 */
fun isCompactFreeformWindow(
    isInMultiWindowMode: Boolean,
    widthDp: Float,
    heightDp: Float,
): Boolean {
    if (!isInMultiWindowMode) return false
    val compactHeight = heightDp > 0f && heightDp < 360f
    val compactWidth = widthDp > 0f && widthDp < 320f
    return compactHeight || compactWidth
}

fun resolveVideoWindowDisplayMode(
    isInPictureInPictureMode: Boolean,
    isInMultiWindowMode: Boolean,
    widthDp: Float,
    heightDp: Float,
    manualFullPageOverride: Boolean = false,
): VideoWindowDisplayMode {
    if (isInPictureInPictureMode) return VideoWindowDisplayMode.PictureInPicture
    if (manualFullPageOverride) return VideoWindowDisplayMode.Standard
    if (!isCompactFreeformWindow(isInMultiWindowMode, widthDp, heightDp)) {
        return VideoWindowDisplayMode.Standard
    }
    val ultraCompact = (heightDp > 0f && heightDp <= 240f) || (widthDp > 0f && widthDp <= 220f)
    return if (ultraCompact) VideoWindowDisplayMode.FreeformMini else VideoWindowDisplayMode.FreeformCompact
}
