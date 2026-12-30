package com.aritxonly.bdfun.core.domain

/** 旋转只为紧凑设备自动进入全屏；展开的大屏保留分栏和手动全屏选择。 */
fun fullscreenAfterVideoRotation(
    landscape: Boolean, smallestWidthDp: Int, autoRotate: Boolean,
    autoFullscreen: Boolean = false,
    portraitFullscreen: Boolean = false,
): Boolean? = when {
    !landscape -> if (autoFullscreen || portraitFullscreen) null else false
    autoRotate && smallestWidthDp in 1 until TabletSmallestWidthDp -> true
    else -> null
}

/** 竖屏视频在全屏时是否保持竖屏；竖屏信息流（story）不受该开关影响，始终竖屏。 */
fun shouldUsePortraitFullscreen(
    portraitVideo: Boolean,
    portraitVideoFullscreenPortrait: Boolean,
    storyMode: Boolean = false,
): Boolean = storyMode || (portraitVideo && portraitVideoFullscreenPortrait)

/** 传感器姿态稳定后在视频页触发的动作；竖屏视频横置时直接进竖屏全屏，避免先转横屏再弹回。 */
enum class VideoPoseAction { RequestLandscape, RequestPortrait, EnterPortraitFullscreen }

fun poseActionForVideo(
    landscape: Boolean,
    fullscreen: Boolean,
    smallestWidthDp: Int,
    autoRotate: Boolean,
    orientationLocked: Boolean,
    portraitVideo: Boolean = false,
    portraitVideoFullscreenPortrait: Boolean = true,
): VideoPoseAction? {
    if (!autoRotate || orientationLocked) return null
    val portraitFullscreen = shouldUsePortraitFullscreen(portraitVideo, portraitVideoFullscreenPortrait)
    if (!fullscreen) {
        if (!landscape || smallestWidthDp !in 1 until TabletSmallestWidthDp) return null
        return if (portraitFullscreen) VideoPoseAction.EnterPortraitFullscreen else VideoPoseAction.RequestLandscape
    }
    if (portraitFullscreen) return null
    return if (landscape) VideoPoseAction.RequestLandscape else VideoPoseAction.RequestPortrait
}
