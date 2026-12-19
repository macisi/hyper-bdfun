package com.aritxonly.bdfun.core.domain

import kotlin.math.abs

/** 恢复系统自动 HDR Headroom（对应 `Window.setDesiredHdrHeadroom(0f)`）。 */
const val HDR_HEADROOM_SYSTEM_DEFAULT = 0f

/** Android `Window.setDesiredHdrHeadroom` 允许的非零合法区间 `[1.0f, 10000.0f]`。 */
const val HDR_HEADROOM_SDR_FLOOR = 1.0f
const val HDR_HEADROOM_MAX_LIMIT = 10_000.0f

/** 半屏详情以 SDR 评论列表和浅/深色背景为主，收敛窗口 HDR 余量避免进退页亮度骤跳。 */
const val INLINE_HDR_HEADROOM = 1.6f

/** 全屏呼出白色控制栏/弹幕输入/面板时适度收窄余量，缓解暗场 HDR 下白色图标刺眼。 */
const val INTERACTING_HDR_HEADROOM = 1.8f

/** 全屏沉浸观看 HDR10/HLG 与杜比视界时的目标窗口余量。 */
const val FULLSCREEN_HDR_HEADROOM = 2.5f
const val FULLSCREEN_DOLBY_VISION_HEADROOM = 2.8f

/** HDR/杜比视界下对 SDR 纯白弹幕施加的柔和亮度衰减系数，避免暗部场景弹幕刺眼。 */
const val HDR_DANMAKU_ALPHA_SCALE = 0.82f
const val DOLBY_VISION_DANMAKU_ALPHA_SCALE = 0.78f

/** HyperOS 4 专版默认开启硬解隧道播放（倍速/响度均衡/异常时自动平滑回退）。 */
const val DEFAULT_TUNNELED_PLAYBACK = true

/** HyperOS 4 专版默认开启 120Hz 自适应高刷弹幕（即 `dm_low_refresh = false`）。 */
const val DEFAULT_DANMAKU_LOW_REFRESH = false

data class HdrWindowDecision(
    val hdrColorMode: Boolean,
    val desiredHdrHeadroom: Float,
    val danmakuAlphaScale: Float,
)

/**
 * 计算播放器窗口的 HDR 色彩模式、目标 `desiredHdrHeadroom` 与弹幕防刺眼系数。
 *
 * 注意：Android `WindowManager.LayoutParams.setDesiredHdrHeadroom` 要求参数必须为 `0.0f`
 * 或在 `[1.0f, 10000.0f]` 闭区间内，传 `(0f, 1f)` 会抛 `IllegalArgumentException`。
 */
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
    val rawTarget = when {
        !fullscreen -> INLINE_HDR_HEADROOM
        interacting -> INTERACTING_HDR_HEADROOM
        isDolbyVision -> FULLSCREEN_DOLBY_VISION_HEADROOM
        else -> FULLSCREEN_HDR_HEADROOM
    }
    val capped = if (panelMaxHdrSdrRatio.isFinite() && panelMaxHdrSdrRatio >= HDR_HEADROOM_SDR_FLOOR) {
        minOf(rawTarget, panelMaxHdrSdrRatio)
    } else {
        rawTarget
    }
    val safeHeadroom = sanitizeDesiredHdrHeadroom(capped)
    val alphaScale = if (isDolbyVision) DOLBY_VISION_DANMAKU_ALPHA_SCALE else HDR_DANMAKU_ALPHA_SCALE
    return HdrWindowDecision(
        hdrColorMode = true,
        desiredHdrHeadroom = safeHeadroom,
        danmakuAlphaScale = alphaScale,
    )
}

/** 保证任何传给 `Window.setDesiredHdrHeadroom` 的值严格落在合法域内。 */
fun sanitizeDesiredHdrHeadroom(value: Float): Float {
    if (!value.isFinite() || value <= 0f) return HDR_HEADROOM_SYSTEM_DEFAULT
    return value.coerceIn(HDR_HEADROOM_SDR_FLOOR, HDR_HEADROOM_MAX_LIMIT)
}

/** 在两个合法 HDR Headroom 档位之间线性插值，防止进出全屏或开关面板瞬间亮度跳变。 */
fun interpolateHdrHeadroom(from: Float, to: Float, fraction: Float): Float {
    val t = fraction.coerceIn(0f, 1f)
    val start = if (from <= 0f) HDR_HEADROOM_SDR_FLOOR else sanitizeDesiredHdrHeadroom(from)
    val end = if (to <= 0f) HDR_HEADROOM_SDR_FLOOR else sanitizeDesiredHdrHeadroom(to)
    return sanitizeDesiredHdrHeadroom(start + (end - start) * t)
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
