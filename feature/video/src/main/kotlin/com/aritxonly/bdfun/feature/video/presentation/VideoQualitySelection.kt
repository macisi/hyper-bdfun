package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.domain.PlaybackQualityOption
import com.aritxonly.bdfun.core.domain.playbackQualityMenu
import com.aritxonly.bdfun.core.domain.standardVideoQualityLabel

data class VideoQualitySelection(
    val selectedId: Int,
    val selectedLabel: String,
    val rows: List<VideoQualitySelectionRow>,
)

data class VideoQualitySelectionRow(
    val id: Int,
    val label: String,
    val description: String? = null,
    val vipLocked: Boolean = false,
    val unavailable: Boolean = false,
)

fun videoQualitySelection(
    media: VideoMediaInput,
    confirmedId: Int?,
    viewerVip: Boolean,
    actualQualityLabel: String? = null,
): VideoQualitySelection {
    val info = media.info
    val selectedId = if (media.autoQuality) 0 else media.requestedQualityId
    val available = info?.qualities.orEmpty()
    val requested = if (selectedId == 0) null else available.firstOrNull { it.id == selectedId }
    val currentLabel = available.firstOrNull { it.id == confirmedId }?.label?.let(::qualityMenuLabel)
    val options = playbackQualityMenu(info, viewerVip).toMutableList()
    val selectedLabel = media.requestedQualityLabel()
    if (selectedId > 0 && options.none { it.id == selectedId }) {
        options += PlaybackQualityOption(selectedId, selectedLabel)
    }
    val current = currentLabel?.let { "当前 $it" }
    val autoLabel = if (selectedId == 0 && !actualQualityLabel.isNullOrBlank()) {
        "自动（$actualQualityLabel）"
    } else {
        "自动"
    }
    val autoDesc = if (selectedId == 0 && !actualQualityLabel.isNullOrBlank()) null else current.takeIf { selectedId == 0 }
    val rows = buildList {
        add(VideoQualitySelectionRow(0, autoLabel, autoDesc))
        options.sortedByDescending { it.id }.forEach { option ->
            val selected = option.id == selectedId
            val unavailable = selected && requested == null && !option.vipLocked
            val reason = when {
                option.vipLocked -> "需要大会员"
                unavailable && info != null -> "本视频暂无此画质"
                else -> null
            }
            val fallback = current.takeIf { selected && confirmedId != option.id }
            add(VideoQualitySelectionRow(
                id = option.id,
                label = qualityMenuLabel(option.label),
                description = listOfNotNull(fallback, reason).joinToString(" · ").ifBlank { null },
                vipLocked = option.vipLocked,
                unavailable = unavailable,
            ))
        }
    }
    return VideoQualitySelection(selectedId, qualityMenuLabel(selectedLabel), rows)
}

internal fun VideoMediaInput.requestedQualityLabel(): String {
    if (autoQuality) return "自动"
    return info?.qualities?.firstOrNull { it.id == requestedQualityId }?.label
        ?: quality?.takeIf { it.id == requestedQualityId }?.label
        ?: info?.supportedQualities?.get(requestedQualityId)
        ?: standardVideoQualityLabel(requestedQualityId)
}
