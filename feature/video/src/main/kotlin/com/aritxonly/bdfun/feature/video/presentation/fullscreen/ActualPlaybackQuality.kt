package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.application.PlaybackVideoTrack
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import kotlin.math.abs

/**
 * 把 Media3 当前选中的视频轨映射为画质菜单使用的名称。
 * 自动档的期望值和实际轨道可能不同（例如配置异常后换编码、或服务端只给低一档），
 * 所以不能直接复用设置里的档位标签。
 */
internal fun actualPlaybackQualityLabel(
    info: PlayInfo?,
    track: PlaybackVideoTrack?,
): String? {
    if (track == null || track.width <= 0 || track.height <= 0) return null
    val qualities = info?.qualities.orEmpty()
    val byId = track.id?.toIntOrNull()?.let { id -> qualities.firstOrNull { it.id == id } }
    val byDimensions = if (byId != null) null else qualities.filter {
        it.width == track.width && it.height == track.height
    }
    val selected = byId ?: closestQuality(byDimensions.orEmpty(), track)
    if (selected != null) return qualityMenuLabel(selected.label)
    return when (minOf(track.width, track.height)) {
        in 4320..Int.MAX_VALUE -> "4320P"
        in 2160..4319 -> "2160P"
        in 1440..2159 -> "1440P"
        in 1080..1439 -> "1080P"
        in 720..1079 -> "720P"
        in 540..719 -> "540P"
        in 480..539 -> "480P"
        in 360..479 -> "360P"
        else -> null
    }
}

/**
 * 同尺寸档位优先看编码，再看码率；信息不足或距离打平时返回 null，
 * 由调用方退回收敛的分辨率文案，避免把“1080P”误报成高码率或高帧率档。
 */
private fun closestQuality(qualities: List<Quality>, track: PlaybackVideoTrack): Quality? {
    if (qualities.isEmpty()) return null
    val codecMatched = if (track.codecs.isNullOrBlank()) emptyList() else qualities.filter {
        it.codec.equals(track.codecs, ignoreCase = true)
    }
    val candidates = codecMatched.ifEmpty { qualities }
    if (candidates.size == 1) return candidates.single()
    if (track.bitrate <= 0) return null
    val measured = candidates.filter { it.bandwidth > 0L }
    if (measured.isEmpty()) return null
    val closest = measured.minByOrNull { abs(it.bandwidth - track.bitrate.toLong()) } ?: return null
    val distance = abs(closest.bandwidth - track.bitrate.toLong())
    return closest.takeIf { measured.count { abs(it.bandwidth - track.bitrate.toLong()) == distance } == 1 }
}
