package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.PlayInfo

data class PlaybackQualityOption(val id: Int, val label: String, val vipLocked: Boolean = false)

private val vipQualityIds = setOf(100, 112, 116, 120, 125, 126, 127)

fun playbackQualityMenu(info: PlayInfo?, viewerVip: Boolean): List<PlaybackQualityOption> {
    if (info == null) return emptyList()
    val available = info.qualities.map { PlaybackQualityOption(it.id, it.label) }
    val visible = available.filter { it.id >= 64 }.ifEmpty { available }
    if (viewerVip) return visible

    val availableIds = available.mapTo(HashSet()) { it.id }
    val locked = info.supportedQualities.mapNotNull { (id, label) ->
        if (id in vipQualityIds && id !in availableIds) PlaybackQualityOption(id, label, vipLocked = true)
        else null
    }
    return (visible + locked).sortedByDescending { it.id }
}

fun standardVideoQualityLabel(id: Int): String = when (id) {
    127 -> "8K"
    126 -> "杜比视界"
    125 -> "HDR"
    120 -> "4K"
    116 -> "1080P60"
    112 -> "1080P+"
    100 -> "智能修复"
    80 -> "1080P"
    74 -> "720P60"
    64 -> "720P"
    32 -> "480P"
    16 -> "360P"
    else -> "${id}P"
}
