package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.SubtitleCue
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

/** 按播放位置查找当前生效字幕；优先二分定位，重叠区间时退回匹配最后一条。 */
fun findActiveSubtitleCue(cues: List<SubtitleCue>, positionMs: Long): SubtitleCue? {
    if (cues.isEmpty()) return null
    var low = 0
    var high = cues.lastIndex
    var candidate = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (cues[mid].fromMs <= positionMs) {
            candidate = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    if (candidate < 0) return null
    if (positionMs <= cues[candidate].toMs) return cues[candidate]
    // 少数非严格递增或重叠字幕，向前短扫几条保证不丢字。
    val stop = (candidate - 8).coerceAtLeast(0)
    for (i in candidate - 1 downTo stop) {
        if (positionMs in cues[i].fromMs..cues[i].toMs) return cues[i]
    }
    return null
}
