package com.aritxonly.bdfun.core.domain

import kotlin.math.abs

/** 恢复系统自动 HDR Headroom（对应 `Window.setDesiredHdrHeadroom(0f)`），放开 HBM HDR / 杜比视界满血亮度激发。 */
const val HDR_HEADROOM_SYSTEM_DEFAULT = 0f

/** Android `Window.setDesiredHdrHeadroom` 允许的非零合法区间 `[1.0f, 10000.0f]`。 */
const val HDR_HEADROOM_SDR_FLOOR = 1.0f
const val HDR_HEADROOM_MAX_LIMIT = 10_000.0f

/** HDR/杜比视界下对 SDR 纯白弹幕施加的柔和亮度衰减系数，避免暗部场景弹幕刺眼。 */
const val HDR_DANMAKU_ALPHA_SCALE = 0.82f
const val DOLBY_VISION_DANMAKU_ALPHA_SCALE = 0.78f

/** HyperOS 4 专版默认开启硬解隧道播放（倍速/响度均衡/异常时自动平滑回退）。 */
const val DEFAULT_TUNNELED_PLAYBACK = true

/** 默认启用 60Hz 弹幕限帧（即 `dm_low_refresh = true`）以降低功耗；用户可在弹幕设置中手动开启 120Hz 高刷弹幕。 */
const val DEFAULT_DANMAKU_LOW_REFRESH = true

data class HdrWindowDecision(
    val hdrColorMode: Boolean,
    val desiredHdrHeadroom: Float,
    val danmakuAlphaScale: Float,
)

/**
 * 计算播放器窗口的 HDR 色彩模式、目标 `desiredHdrHeadroom` 与弹幕防刺眼系数。
 *
 * HDR10 / HLG / 杜比视界无论半屏还是全屏都保持 [HDR_HEADROOM_SYSTEM_DEFAULT]（`0f`），
 * 交由系统 HBM / DVS 管线按面板原生 HDR/SDR 曲线激发峰值亮度，避免主动限帽导致画面失去 HDR 效果
 * 或在 `highestHdrSdrRatio == 1.0f` 的机型上被压回 SDR；白字弹幕防刺眼则由 [danmakuAlphaScale] 独立控制。
 */
@Suppress("UNUSED_PARAMETER")
fun decideHdrWindow(
    isHdr: Boolean,
    isDolbyVision: Boolean = false,
    fullscreen: Boolean = false,
    interacting: Boolean = false,
    panelMaxHdrSdrRatio: Float = 0f,
): HdrWindowDecision {
    if (!isHdr && !isDolbyVision) {
        return HdrWindowDecision(
            hdrColorMode = false,
            desiredHdrHeadroom = HDR_HEADROOM_SYSTEM_DEFAULT,
            danmakuAlphaScale = 1f,
        )
    }
    val alphaScale = if (isDolbyVision) DOLBY_VISION_DANMAKU_ALPHA_SCALE else HDR_DANMAKU_ALPHA_SCALE
    return HdrWindowDecision(
        hdrColorMode = true,
        desiredHdrHeadroom = HDR_HEADROOM_SYSTEM_DEFAULT,
        danmakuAlphaScale = alphaScale,
    )
}

/** 保证任何传给 `Window.setDesiredHdrHeadroom` 的值严格落在合法域内。 */
fun sanitizeDesiredHdrHeadroom(value: Float): Float {
    if (!value.isFinite() || value <= 0f) return HDR_HEADROOM_SYSTEM_DEFAULT
    return value.coerceIn(HDR_HEADROOM_SDR_FLOOR, HDR_HEADROOM_MAX_LIMIT)
}

/**
 * 判定当前播放条件是否启用 `DefaultTrackSelector` 硬解隧道播放（Tunneled Playback）：
 * - 用户开启持久化开关；
 * - 未开启软件响度均衡（避免与 `LoudnessNormalizationAudioProcessor` PCM 链冲突）；
 * - 当前为原速 `1.0x` 且视频轨启用（倍速播放交由自研 WSOLA 浮点链无缝处理）；
 * - 当前流未发生过隧道解码器首帧前回退。
 */
fun resolveTunneledPlaybackEnabled(
    settingEnabled: Boolean,
    loudnessEq: Boolean,
    speed: Float = 1f,
    videoEnabled: Boolean = true,
    fallbackTriggered: Boolean = false,
): Boolean = settingEnabled &&
    !loudnessEq &&
    videoEnabled &&
    !fallbackTriggered &&
    speed.isFinite() &&
    abs(speed - 1f) < 0.001f
