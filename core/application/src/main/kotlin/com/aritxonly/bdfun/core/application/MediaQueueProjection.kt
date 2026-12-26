package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.domain.ListenCurrentMedia
import com.aritxonly.bdfun.core.domain.ListenEffectiveScope
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenModeInput
import com.aritxonly.bdfun.core.domain.ListenTrackKey
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.locateCurrentEpisodeIndex
import com.aritxonly.bdfun.core.domain.resolveActiveQueueIndex
import com.aritxonly.bdfun.core.domain.resolveListenEffectiveScope
import com.aritxonly.bdfun.core.model.video.VideoPage

/** 系统媒体控件 / 蓝牙 AVRCP 使用的统一队列投影。 */
data class EffectiveMediaQueue(
    val entries: List<MediaQueueEntry>,
    val currentIndex: Int,
    val isCrossVideoQueue: Boolean,
    val scope: ListenEffectiveScope = if (isCrossVideoQueue) {
        ListenEffectiveScope.SourceQueue
    } else {
        ListenEffectiveScope.CurrentVideoOnly
    },
    val targetKeys: List<ListenTrackKey> = emptyList(),
    val queueGeneration: Long = 0L,
)

/**
 * 统一映射分 P / 合集 / 跨稿件待播队列：
 * - 与听音乐列表循环的生效范围保持同一来源；
 * - 普通视频保留「单 P 且存在队列时暴露跨稿件队列，多 P 优先暴露分 P」行为。
 */
fun buildEffectiveMediaQueue(
    mode: ListenModeInput,
    media: ListenCurrentMedia,
    pages: List<VideoPage>,
    queueState: PlaybackQueueState,
    explicit: ListenListSelection = ListenListSelection.Auto,
): EffectiveMediaQueue {
    val queueInput = queueState.toListenQueueInput()
    val resolvedScope = resolveListenEffectiveScope(mode, media, queueInput, explicit)
    if (resolvedScope == ListenEffectiveScope.NativeCollection && media.episodes.size > 1) {
        val entries = media.episodes.mapIndexed { index, episode ->
            MediaQueueEntry(
                mediaId = "ep:${episode.bvid}:${episode.cid}:$index",
                title = episode.title.ifBlank { "第 ${index + 1} 集" },
                subtitle = formatDuration(episode.duration),
            )
        }
        val keys = media.episodes.map { ListenTrackKey(it.bvid, it.cid) }
        val currentIndex = locateCurrentEpisodeIndex(media.episodes, media.bvid, media.cid).coerceAtLeast(0)
        return EffectiveMediaQueue(
            entries = entries,
            currentIndex = currentIndex,
            isCrossVideoQueue = false,
            scope = ListenEffectiveScope.NativeCollection,
            targetKeys = keys,
        )
    }
    val activeQueueIndex = resolveActiveQueueIndex(queueInput, media.bvid, media.cid)
    val projectCrossQueue = resolvedScope == ListenEffectiveScope.SourceQueue &&
        queueState.items.isNotEmpty() && activeQueueIndex >= 0 &&
        (mode.audioOnly || pages.size <= 1 || queueState.launchMode == PlaybackQueueLaunchMode.ExplicitList)
    if (projectCrossQueue && (queueState.items.size > 1 || mode.audioOnly)) {
        val entries = queueState.items.mapIndexed { index, item ->
            MediaQueueEntry(
                mediaId = "q:${item.bvid}:${item.cid}:$index",
                title = item.title.ifBlank { "第 ${index + 1} 首" },
                subtitle = item.ownerName.ifBlank { formatDuration(item.duration) },
            )
        }
        val keys = queueState.items.map { ListenTrackKey(it.bvid, it.cid) }
        return EffectiveMediaQueue(
            entries = entries,
            currentIndex = activeQueueIndex,
            isCrossVideoQueue = true,
            scope = ListenEffectiveScope.SourceQueue,
            targetKeys = keys,
            queueGeneration = queueState.generation,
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
    val keys = pages.map { ListenTrackKey(media.bvid, it.cid) }
    val currentIndex = pages.indexOfFirst { it.cid == media.cid }.coerceAtLeast(0)
    return EffectiveMediaQueue(
        entries = entries,
        currentIndex = currentIndex,
        isCrossVideoQueue = false,
        scope = ListenEffectiveScope.CurrentVideoOnly,
        targetKeys = keys,
    )
}

fun buildEffectiveMediaQueue(
    pages: List<VideoPage>,
    currentCid: Long,
    queueState: PlaybackQueueState,
    currentBvid: String,
): EffectiveMediaQueue = buildEffectiveMediaQueue(
    mode = ListenModeInput(audioOnly = false, loopMode = 0, autoPlayNext = true),
    media = ListenCurrentMedia(bvid = currentBvid, cid = currentCid, parts = pages),
    pages = pages,
    queueState = queueState,
    explicit = ListenListSelection.Auto,
)
