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

/** 传感器姿态稳定后要请求的朝向；null 表示不干预。 */
enum class VideoRotationTarget { Landscape, Portrait }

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

/**
 * 视频页姿态监听要请求的朝向。
 *
 * - 关闭自动旋转 / 已锁定方向：不干预；
 * - 已经全屏：姿态翻转就跟着转（横屏 ↔ 竖屏）；
 * - 还没全屏：只有紧凑手机转到横屏才请求横屏，交给 [fullscreenAfterVideoRotation]
 *   把页面带进横屏全屏。平板横屏本来就是分栏，不能在这里抢系统旋转。
 * - 半屏时的竖屏姿态不做事：页面本来就是锁竖屏的，再请求一次只会和 idle 锁打架。
 */
fun rotationTargetForPose(
    landscape: Boolean,
    fullscreen: Boolean,
    smallestWidthDp: Int,
    autoRotate: Boolean,
    orientationLocked: Boolean,
): VideoRotationTarget? = when (
    poseActionForVideo(
        landscape = landscape,
        fullscreen = fullscreen,
        smallestWidthDp = smallestWidthDp,
        autoRotate = autoRotate,
        orientationLocked = orientationLocked,
        portraitVideo = false,
    )
) {
    VideoPoseAction.RequestLandscape -> VideoRotationTarget.Landscape
    VideoPoseAction.RequestPortrait -> VideoRotationTarget.Portrait
    VideoPoseAction.EnterPortraitFullscreen, null -> null
}
