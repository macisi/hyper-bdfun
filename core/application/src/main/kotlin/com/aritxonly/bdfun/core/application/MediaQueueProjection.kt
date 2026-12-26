package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.model.video.VideoPage

/** 系统媒体控件 / 蓝牙 AVRCP 使用的统一队列投影。 */
data class EffectiveMediaQueue(
    val entries: List<MediaQueueEntry>,
    val currentIndex: Int,
    val isCrossVideoQueue: Boolean,
)

/**
 * 统一映射分 P 列表与跨稿件待播队列：
 * - 单 P 稿件且存在多条待播队列时，把跨稿件待播队列暴露给媒体中心/车机 AVRCP；
 * - 其余场景优先映射当前稿件的分 P / 合集条目。
 */
fun buildEffectiveMediaQueue(
    pages: List<VideoPage>,
    currentCid: Long,
    queueState: PlaybackQueueState,
    currentBvid: String,
): EffectiveMediaQueue {
    val activeQueueIndex = if (queueState.index in queueState.items.indices) {
        queueState.index
    } else {
        queueState.items.indexOfFirst { it.bvid == currentBvid }
    }
    if (pages.size <= 1 && queueState.items.size > 1 && activeQueueIndex >= 0) {
        val entries = queueState.items.mapIndexed { index, item ->
            MediaQueueEntry(
                mediaId = "q:${item.bvid}:$index",
                title = item.title.ifBlank { "第 ${index + 1} 首" },
                subtitle = item.ownerName.ifBlank { formatDuration(item.duration) },
            )
        }
        return EffectiveMediaQueue(
            entries = entries,
            currentIndex = activeQueueIndex,
            isCrossVideoQueue = true,
        )
    }
    if (pages.isEmpty()) {
        return EffectiveMediaQueue(emptyList(), 0, isCrossVideoQueue = false)
    }
    val entries = pages.mapIndexed { index, page ->
        MediaQueueEntry(
            mediaId = "p:${page.cid}",
            title = page.part.ifBlank { "第 ${index + 1} 集" },
            subtitle = formatDuration(page.duration),
        )
    }
    val currentIndex = pages.indexOfFirst { it.cid == currentCid }.coerceAtLeast(0)
    return EffectiveMediaQueue(
        entries = entries,
        currentIndex = currentIndex,
        isCrossVideoQueue = false,
    )
}
