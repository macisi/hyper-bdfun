package com.aritxonly.bdfun.core.domain

import kotlin.math.roundToInt

data class PipAspectRatio(
    val numerator: Int,
    val denominator: Int,
)

private const val MIN_PIP_ASPECT = 0.42f
private const val MAX_PIP_ASPECT = 2.38f

/**
 * 将视频真实分辨率映射为系统画中画允许的宽高比：
 * Android `PictureInPictureParams` 要求宽高比严格位于 `[1/2.39, 2.39]` 之间，
 * 超宽（如 21:9 以上）或超窄竖屏需钳制到安全边界，无分辨率信息时回落 16:9。
 */
fun resolveVideoPipAspectRatio(videoWidth: Int, videoHeight: Int): PipAspectRatio {
    if (videoWidth <= 0 || videoHeight <= 0) return PipAspectRatio(16, 9)
    val ratio = videoWidth.toFloat() / videoHeight.toFloat()
    if (!ratio.isFinite() || ratio <= 0f) return PipAspectRatio(16, 9)
    if (ratio in MIN_PIP_ASPECT..MAX_PIP_ASPECT) {
        return PipAspectRatio(videoWidth, videoHeight)
    }
    val clamped = ratio.coerceIn(MIN_PIP_ASPECT, MAX_PIP_ASPECT)
    return PipAspectRatio((clamped * 1000f).roundToInt(), 1000)
}

/**
 * 判定当前视频页是否允许开启系统级自动跟手缩窗（`setAutoEnterEnabled`）：
 * 需同时开启后台播放、后台默认画中画，非纯音频模式，且正在播放未结束。
 */
fun shouldAutoEnterVideoPip(
    backgroundPlay: Boolean,
    backgroundPip: Boolean,
    audioOnly: Boolean,
    playing: Boolean,
    ended: Boolean,
): Boolean = backgroundPlay && backgroundPip && !audioOnly && playing && !ended

/**
 * 已向系统声明 `setAutoEnterEnabled(true)` 时不能再手动 `enterPictureInPictureMode`：
 * 系统会跟手把小窗缩到角落，手动调用会打断这段一镜到底转场。
 */
fun shouldDeferPipToSystemAutoEnter(autoEnterEnabled: Boolean): Boolean = autoEnterEnabled

/**
 * 画中画小窗内是否继续展示字幕：未处于小窗模式时始终受常规字幕开关控制；
 * 进入画中画小窗后仅在 [pipSubtitlesEnabled] 为 true 时渲染字幕，关闭时不改动原字幕轨选择。
 */
fun shouldShowSubtitlesInPlayer(
    pictureInPicture: Boolean,
    pipSubtitlesEnabled: Boolean,
): Boolean = !pictureInPicture || pipSubtitlesEnabled

/**
 * 画中画小窗内是否继续展示弹幕：未处于小窗模式时始终受常规弹幕开关控制；
 * 进入画中画小窗后仅在 [pipDanmakuEnabled] 为 true 时渲染弹幕，关闭时不改动原弹幕开关状态。
 */
fun shouldShowDanmakuInPlayer(
    pictureInPicture: Boolean,
    pipDanmakuEnabled: Boolean,
): Boolean = !pictureInPicture || pipDanmakuEnabled
