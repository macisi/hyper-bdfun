package com.aritxonly.bdfun.core.domain

import kotlin.math.abs

/** 激活空间音频偏好所需的最低多声道数（5.1 及以上声道）。 */
const val SPATIAL_AUDIO_MIN_CHANNEL_COUNT = 6

/** 后台纯听音频直通允许的 1.0x 原速误差容限。 */
const val AUDIO_OFFLOAD_SPEED_TOLERANCE = 0.01f

/**
 * 播放器轨道与音频直通联合策略快照（单一纯函数输出，避免前后台与纯听状态各自猜策略）。
 */
data class PlaybackModePolicy(
    val videoTrackEnabled: Boolean,
    val audioOffloadEnabled: Boolean,
)

/**
 * 统一判定当前播放模式下的视频轨开关与 DSP 硬件音频直通开关：
 * - `videoTrackEnabled`：用户纯听时恒关；退后台且非画中画时关闭省流；
 * - `audioOffloadEnabled`：用户纯听 **或** 后台非画中画时，只要未开响度均衡且为 1.0x 原速即启用。
 *   这样在听音乐模式下退后台再从超级岛回页时，`audioOffloadEnabled` 全程保持 `true`，
 *   不会在 `ON_RESUME` 触发 `ENABLED -> DISABLED` 销毁重建 `AudioTrack`。
 */
fun resolvePlaybackModePolicy(
    userAudioOnly: Boolean,
    appInBackground: Boolean,
    inPip: Boolean,
    speed: Float,
    loudnessEq: Boolean,
): PlaybackModePolicy = PlaybackModePolicy(
    videoTrackEnabled = resolveEffectiveVideoTrackEnabled(userAudioOnly, appInBackground, inPip),
    audioOffloadEnabled = resolveBackgroundAudioOffload(
        audioOnlyBackground = userAudioOnly || (appInBackground && !inPip),
        speed = speed,
        loudnessEq = loudnessEq,
    ),
)

/**
 * 判定后台纯听视频模式是否启用 DSP 硬件音频直通（AudioOffload）：
 * - 仅当处于纯听/后台纯听状态；
 * - 未开启软件响度均衡（`!loudnessEq`），保障 `LoudnessNormalizationAudioProcessor` 生效；
 * - 当前为原速 `1.0x`（`abs(speed - 1.0f) <= 0.01f`），倍速时无缝交回自研 WSOLA 浮点链。
 */
fun resolveBackgroundAudioOffload(
    audioOnlyBackground: Boolean,
    speed: Float,
    loudnessEq: Boolean,
): Boolean =
    audioOnlyBackground &&
        !loudnessEq &&
        speed.isFinite() &&
        abs(speed - 1.0f) <= AUDIO_OFFLOAD_SPEED_TOLERANCE

/**
 * 判定当前播放是否应激活空间音频（Spatializer）偏好：
 * - 系统 `Spatializer` 可用且已开启；
 * - 当前内容具备多声道（`channelCount >= 6` / 5.1+）或显式空间音轨特征（如 E-AC-3 JOC / AC-4 / IAMF）。
 */
fun resolveSpatialAudioPreferred(
    available: Boolean,
    enabled: Boolean,
    channelCount: Int,
    explicitSpatialTrack: Boolean = false,
): Boolean =
    available &&
        enabled &&
        (channelCount >= SPATIAL_AUDIO_MIN_CHANNEL_COUNT || explicitSpatialTrack)
