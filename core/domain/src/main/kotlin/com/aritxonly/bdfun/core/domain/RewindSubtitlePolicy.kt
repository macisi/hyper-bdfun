package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.SubtitleTrack

const val REWIND_SUBTITLE_MIN_DELTA_MS: Long = 2_000L
const val REWIND_SUBTITLE_MAX_DELTA_MS: Long = 30_000L
const val REWIND_SUBTITLE_MIN_HOLD_MS: Long = 10_000L
const val REWIND_SUBTITLE_MAX_HOLD_MS: Long = 30_000L

data class RewindSubtitleWindow(
    val startPositionMs: Long,
    val endPositionMs: Long,
) {
    fun isActiveAt(positionMs: Long): Boolean = positionMs in startPositionMs..endPositionMs
}

/**
 * Apple TV+ 风格「回退自动显示字幕」策略：
 * 当用户回退 2s..30s 时，在 [toPositionMs, min(max(fromPositionMs, toPositionMs + 10s), toPositionMs + 30s)]
 * 区间内临时显示字幕，回看结束（或手动操作字幕开关）后自动收起。
 */
fun computeRewindSubtitleWindow(
    fromPositionMs: Long,
    toPositionMs: Long,
): RewindSubtitleWindow? {
    val safeTo = toPositionMs.coerceAtLeast(0L)
    val deltaMs = fromPositionMs - safeTo
    if (deltaMs !in REWIND_SUBTITLE_MIN_DELTA_MS..REWIND_SUBTITLE_MAX_DELTA_MS) {
        return null
    }
    val rawEnd = maxOf(fromPositionMs, safeTo + REWIND_SUBTITLE_MIN_HOLD_MS)
    val cappedEnd = minOf(rawEnd, safeTo + REWIND_SUBTITLE_MAX_HOLD_MS)
    return RewindSubtitleWindow(
        startPositionMs = safeTo,
        endPositionMs = cappedEnd,
    )
}

/**
 * 当视频已有可用字幕轨但尚未选中任何一条时，按优先序挑一条最合适的字幕用于回退临时展示：
 * 非 AI 中文 > 首个非 AI 字幕 > AI 中文 > 列表首条。
 */
fun pickPreferredRewindSubtitleTrack(tracks: List<SubtitleTrack>): SubtitleTrack? {
    if (tracks.isEmpty()) return null
    return tracks.firstOrNull { !it.isAi && isChineseSubtitleTrack(it) }
        ?: tracks.firstOrNull { !it.isAi }
        ?: tracks.firstOrNull { isChineseSubtitleTrack(it) }
        ?: tracks.firstOrNull()
}

private fun isChineseSubtitleTrack(track: SubtitleTrack): Boolean {
    val id = track.id.lowercase()
    val label = track.label.lowercase()
    return id.startsWith("zh") ||
        id.startsWith("cn") ||
        id.contains("chs") ||
        id.contains("cht") ||
        label.contains("中文") ||
        label.contains("简体") ||
        label.contains("繁体")
}
