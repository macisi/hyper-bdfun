package com.aritxonly.bdfun.core.domain

import kotlin.math.abs
import kotlin.math.roundToInt

/** LTPO 面板常见视频刷新率档位（Hz）。 */
val LTPO_VIDEO_REFRESH_BUCKETS = floatArrayOf(24f, 25f, 30f, 48f, 50f, 60f, 90f, 120f)

/** 视频轨帧率未知或非法时的安全回退档位。 */
const val DEFAULT_VIDEO_REFRESH_HZ = 60f

/** 全屏操作播放器控件或高刷弹幕开启时放宽到的目标高刷帧率。 */
const val INTERACTION_REFRESH_HZ = 120f

/** 松手后继续保留操作帧率的时间，避免刚停手就切刷新率、动画正好卡在切换那一拍。 */
const val INTERACTION_LINGER_MS = 1_200L

/** 解析 B 站元数据里的帧率字符串（如 "60"、"23.976"、"24000/1001"）；无法解析返回 0f。 */
fun parseVideoFrameRate(raw: String?): Float {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return 0f
    val slash = text.indexOf('/')
    if (slash > 0 && slash < text.lastIndex) {
        val num = text.substring(0, slash).trim().toFloatOrNull() ?: return 0f
        val den = text.substring(slash + 1).trim().toFloatOrNull() ?: return 0f
        if (!num.isFinite() || !den.isFinite() || num <= 0f || den <= 0f) return 0f
        return num / den
    }
    val value = text.toFloatOrNull() ?: return 0f
    return if (value.isFinite() && value > 0f) value else 0f
}

/**
 * 将 Media3 `Format.frameRate` 归一化到 LTPO 常见整数档位：
 * - 吸收 NTSC 1000/1001 小数帧率（23.976→24、29.97→30、47.952→48、59.94→60、119.88→120）；
 * - 低帧率（如 12/15fps）优先倍频到无抖动整数倍档位（24/30Hz）；
 * - 非常规帧率向上取不丢帧的最近档位；未知/非法值回退 [fallbackHz]。
 */
fun normalizeVideoFrameRateHz(
    rawFps: Float,
    fallbackHz: Float = DEFAULT_VIDEO_REFRESH_HZ,
): Float {
    if (!rawFps.isFinite() || rawFps <= 0f) return fallbackHz
    if (rawFps >= LTPO_VIDEO_REFRESH_BUCKETS.last()) return LTPO_VIDEO_REFRESH_BUCKETS.last()

    var nearestBucket = 0f
    var nearestDelta = Float.MAX_VALUE
    for (bucket in LTPO_VIDEO_REFRESH_BUCKETS) {
        val tolerance = maxOf(0.45f, bucket * 0.015f)
        val delta = abs(rawFps - bucket)
        if (delta <= tolerance && delta < nearestDelta) {
            nearestDelta = delta
            nearestBucket = bucket
        }
    }
    if (nearestBucket > 0f) return nearestBucket

    if (rawFps < LTPO_VIDEO_REFRESH_BUCKETS.first()) {
        for (bucket in LTPO_VIDEO_REFRESH_BUCKETS) {
            val factor = (bucket / rawFps).roundToInt()
            if (factor in 2..5 && abs(rawFps * factor - bucket) <= 0.45f) {
                return bucket
            }
        }
        return LTPO_VIDEO_REFRESH_BUCKETS.first()
    }

    return LTPO_VIDEO_REFRESH_BUCKETS.firstOrNull { it >= rawFps } ?: LTPO_VIDEO_REFRESH_BUCKETS.last()
}

/** 保留 1500ms 静止门槛和 0/1/视频档位请求值，窗口能力由 Android 适配层处理。 */
fun targetPlaybackRefreshRate(
    enabled: Boolean,
    idleMs: Long,
    playing: Boolean,
    fullscreen: Boolean,
    videoFrameRate: Float = DEFAULT_VIDEO_REFRESH_HZ,
): Float = when {
    !enabled || idleMs < 1500L -> 0f
    playing || fullscreen -> normalizeVideoFrameRateHz(videoFrameRate)
    else -> 1f
}

/**
 * 播放器窗口与视频 Surface 的协同帧率决策：
 * - [windowHz]：窗口期望刷新率（0f 表示交还系统）；
 * - [surfaceFrameRateHz]：下发给视频 `Surface.setFrameRate` 的帧率（0f 表示清除锁定）；
 * - [fixedSourceSurface]：是否以 `FRAME_RATE_COMPATIBILITY_FIXED_SOURCE` 精准匹配源帧率。
 */
data class PlayerFrameRateDecision(
    val windowHz: Float,
    val surfaceFrameRateHz: Float,
    val fixedSourceSurface: Boolean,
)

/**
 * 计算播放器 LTPO 动态刷新率（ARR/VRR）：
 * - 半屏 → 全部置 0（评论列表保持 120Hz 原生丝滑滚动，且不让视频 Surface 把整窗拉低）；
 * - 全屏触控/控件打开/拖动进度条 → 瞬间切回 120Hz（受面板上限约束），清除 Surface FIXED_SOURCE 锁频；
 * - 全屏暂停且静止 → 交还系统（0f）；
 * - 全屏静止播放 + 开启 120Hz 高刷弹幕（且面板支持 >60Hz）→ 维持高刷窗口，不锁低频 Surface；
 * - 全屏静止播放 + 未开启高刷弹幕 → 视频 Surface 锁 `FIXED_SOURCE` + 无缝切帧，窗口平滑落档至真实视频帧率。
 */
fun decidePlayerFrameRate(
    playing: Boolean,
    interacting: Boolean,
    fullscreen: Boolean,
    videoFrameRate: Float = DEFAULT_VIDEO_REFRESH_HZ,
    highRefreshDanmaku: Boolean = false,
    panelMaxRefreshHz: Float = INTERACTION_REFRESH_HZ,
    enabled: Boolean = true,
    allowLtpoVrr: Boolean = true,
): PlayerFrameRateDecision {
    if (!enabled || !fullscreen || !allowLtpoVrr) {
        return PlayerFrameRateDecision(windowHz = 0f, surfaceFrameRateHz = 0f, fixedSourceSurface = false)
    }
    val maxHz = if (panelMaxRefreshHz.isFinite() && panelMaxRefreshHz > 0f) {
        panelMaxRefreshHz
    } else {
        INTERACTION_REFRESH_HZ
    }
    val highHz = maxHz
    if (interacting) {
        return PlayerFrameRateDecision(windowHz = highHz, surfaceFrameRateHz = 0f, fixedSourceSurface = false)
    }
    if (!playing) {
        return PlayerFrameRateDecision(windowHz = 0f, surfaceFrameRateHz = 0f, fixedSourceSurface = false)
    }
    if (highRefreshDanmaku && maxHz > DEFAULT_VIDEO_REFRESH_HZ) {
        return PlayerFrameRateDecision(windowHz = highHz, surfaceFrameRateHz = 0f, fixedSourceSurface = false)
    }
    val videoHz = minOf(normalizeVideoFrameRateHz(videoFrameRate), maxHz)
    return PlayerFrameRateDecision(
        windowHz = videoHz,
        surfaceFrameRateHz = videoHz,
        fixedSourceSurface = true,
    )
}

fun playerWindowRefreshRateHz(
    playing: Boolean,
    interacting: Boolean,
    fullscreen: Boolean,
    videoFrameRate: Float = DEFAULT_VIDEO_REFRESH_HZ,
    highRefreshDanmaku: Boolean = false,
    panelMaxRefreshHz: Float = INTERACTION_REFRESH_HZ,
    enabled: Boolean = true,
    allowLtpoVrr: Boolean = true,
): Float = decidePlayerFrameRate(
    playing = playing,
    interacting = interacting,
    fullscreen = fullscreen,
    videoFrameRate = videoFrameRate,
    highRefreshDanmaku = highRefreshDanmaku,
    panelMaxRefreshHz = panelMaxRefreshHz,
    enabled = enabled,
    allowLtpoVrr = allowLtpoVrr,
).windowHz
