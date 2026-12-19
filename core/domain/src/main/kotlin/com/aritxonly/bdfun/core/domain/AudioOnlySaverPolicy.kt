package com.aritxonly.bdfun.core.domain

const val DEFAULT_AUDIO_ONLY_MODE = 0
private const val LIVE_ORIGINAL_QUALITY_QN = 10000

/**
 * 根据「默认仅播声音」设置和当前网络类型，决定进入视频详情页时是否默认开启仅播声音：
 * - `0`：关闭
 * - `1`：仅移动网络自动仅播声音
 * - `2`：始终默认仅播声音
 */
fun resolveInitialVideoAudioOnly(mode: Int, isCellular: Boolean): Boolean = when (mode) {
    2 -> true
    1 -> isCellular
    else -> false
}

/**
 * 决定播放器视频轨当前是否应该启用：
 * - 用户主动开启纯听时始终关闭；
 * - 退到后台且非画中画时关闭视频轨省流；
 * - 画中画中（非用户纯听）保留视频轨。
 */
fun resolveEffectiveVideoTrackEnabled(
    userAudioOnly: Boolean,
    inBackground: Boolean,
    inPip: Boolean,
): Boolean = !userAudioOnly && (!inBackground || inPip)

/**
 * 直播真纯音频流不可用时，回退到非原画的最低可用正数清晰度 `qn`；
 * 若仅有原画等正数清晰度则返回最低正数清晰度；列表无正数清晰度则返回 `null`。
 */
fun resolveLiveFallbackQuality(qualities: List<Pair<Int, String>>): Int? {
    val positive = qualities.filter { it.first > 0 }
    if (positive.isEmpty()) return null
    return positive
        .filter { (qn, label) -> qn != LIVE_ORIGINAL_QUALITY_QN && label != "原画" }
        .minOfOrNull { it.first }
        ?: positive.minOfOrNull { it.first }
}
