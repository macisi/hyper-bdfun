package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage

/** 播放队列的业务来源，禁止通过展示文案反推业务入口。 */
enum class PlaybackQueueOrigin {
    Legacy,
    History,
    Favorites,
    WatchLater,
    Space,
    Playlist,
}

/** 队列进入方式：区分历史单条进入、用户明确启动列表以及沿用现有行为的入口。 */
enum class PlaybackQueueLaunchMode {
    Default,
    HistorySingleItem,
    ExplicitList,
}

/** 稳定的曲目标识，避免仅靠下标在重排或切分 P 后错位。 */
data class ListenTrackKey(val bvid: String, val cid: Long = 0L) {
    fun matches(otherBvid: String, otherCid: Long): Boolean =
        bvid.isNotBlank() && bvid == otherBvid && (cid <= 0L || otherCid <= 0L || cid == otherCid)
}

/** 听音乐会话内的显式循环列表选择。 */
sealed interface ListenListSelection {
    data object Auto : ListenListSelection
    data class SourceQueue(val queueGeneration: Long = 0L) : ListenListSelection
    data class NativeCollection(val collectionId: String, val title: String = "") : ListenListSelection
}

enum class ListenCollectionLoadStatus {
    Loading,
    Failed,
    ConfirmedNone,
    ConfirmedCollection,
}

enum class ListenEffectiveScope {
    NativeCollection,
    SourceQueue,
    CurrentVideoOnly,
}

/** 统一的前后台与系统媒体控件切歌决策结果。 */
sealed interface ListenTrackDecision {
    data object RepeatSingle : ListenTrackDecision
    data class PlayPart(val page: VideoPage) : ListenTrackDecision
    data class PlayEpisode(val episode: VideoEpisode, val restart: Boolean = false) : ListenTrackDecision
    data class PlayQueueItem(
        val item: VideoItem,
        val targetIndex: Int,
        val trackKey: ListenTrackKey = ListenTrackKey(item.bvid, item.cid),
    ) : ListenTrackDecision
    data object WaitForQueue : ListenTrackDecision
    data object WaitForCollection : ListenTrackDecision
    data object StopWithCollectionRetry : ListenTrackDecision
    data object ReloadCollection : ListenTrackDecision
    data object Stop : ListenTrackDecision
}

fun ListenTrackDecision.isPlayableTarget(): Boolean =
    this is ListenTrackDecision.PlayPart || this is ListenTrackDecision.PlayEpisode ||
        this is ListenTrackDecision.PlayQueueItem

data class ListenModeInput(
    val audioOnly: Boolean, val loopMode: Int,
    val autoPlayNext: Boolean, val singleTrackPlay: Boolean = false,
)

data class ListenCurrentMedia(
    val bvid: String,
    val cid: Long,
    val parts: List<VideoPage> = emptyList(),
    val episodes: List<VideoEpisode> = emptyList(),
    val collectionId: String? = null,
    val collectionTitle: String = "",
    val collectionStatus: ListenCollectionLoadStatus = ListenCollectionLoadStatus.ConfirmedNone,
)

data class ListenQueueInput(
    val items: List<VideoItem> = emptyList(),
    val index: Int = -1,
    val origin: PlaybackQueueOrigin = PlaybackQueueOrigin.Legacy,
    val launchMode: PlaybackQueueLaunchMode = PlaybackQueueLaunchMode.Default,
    val autoContinue: Boolean = true,
    val loadingMore: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val shuffledOrder: List<Int> = emptyList(),
    val sourceLabel: String = "",
    val collectionTitle: String = "",
    val generation: Long = 0L,
)

fun nativeCollectionId(detail: VideoDetail): String? {
    if (detail.episodes.size <= 1) return null
    if (detail.isPgc && detail.seasonId > 0L) return "pgc:${detail.seasonId}"
    if (detail.ugcSeasonId > 0L) return "ugc:${detail.ugcSeasonId}"
    val first = detail.episodes.first()
    return "ep:${first.bvid}:${first.cid}"
}

fun listenCurrentMediaFromDetail(
    detail: VideoDetail?,
    bvid: String,
    cid: Long,
    loading: Boolean = false,
    failed: Boolean = false,
): ListenCurrentMedia {
    if (detail != null && (detail.bvid == bvid || bvid.isBlank())) {
        val colId = nativeCollectionId(detail)
        val status = if (colId != null) {
            ListenCollectionLoadStatus.ConfirmedCollection
        } else {
            ListenCollectionLoadStatus.ConfirmedNone
        }
        return ListenCurrentMedia(
            bvid = bvid.ifBlank { detail.bvid },
            cid = cid,
            parts = detail.pages,
            episodes = detail.episodes,
            collectionId = colId,
            collectionTitle = detail.seasonTitle,
            collectionStatus = status,
        )
    }
    val status = when {
        loading -> ListenCollectionLoadStatus.Loading
        failed -> ListenCollectionLoadStatus.Failed
        else -> ListenCollectionLoadStatus.ConfirmedNone
    }
    return ListenCurrentMedia(bvid = bvid, cid = cid, collectionStatus = status)
}

/** 按稳定标识定位当前曲目在原生合集中的原始顺序位置，兼容多 P 稿件只录入首 P cid 的场景。 */
fun locateCurrentEpisodeIndex(episodes: List<VideoEpisode>, bvid: String, cid: Long): Int {
    if (episodes.isEmpty()) return -1
    if (bvid.isNotBlank() && cid > 0L) {
        episodes.indexOfFirst { it.bvid == bvid && it.cid == cid }.takeIf { it >= 0 }?.let { return it }
    }
    if (bvid.isNotBlank()) {
        episodes.indexOfFirst { it.bvid == bvid }.takeIf { it >= 0 }?.let { return it }
    }
    if (cid > 0L) {
        episodes.indexOfFirst { it.cid == cid && (bvid.isBlank() || it.bvid.isBlank()) }
            .takeIf { it >= 0 }?.let { return it }
    }
    return -1
}

fun resolveActiveQueueIndex(
    queue: ListenQueueInput,
    currentBvid: String,
    currentCid: Long = 0L,
): Int {
    if (queue.items.isEmpty()) return -1
    if (queue.index in queue.items.indices) {
        if (currentBvid.isBlank() || queue.items[queue.index].bvid == currentBvid) return queue.index
    }
    if (currentBvid.isNotBlank() && currentCid > 0L) {
        queue.items.indexOfFirst { it.bvid == currentBvid && it.cid == currentCid }
            .takeIf { it >= 0 }?.let { return it }
    }
    if (currentBvid.isNotBlank()) {
        queue.items.indexOfFirst { it.bvid == currentBvid }.takeIf { it >= 0 }?.let { return it }
    }
    return -1
}

fun shouldClearExplicitSelection(
    selection: ListenListSelection,
    currentBvid: String,
    currentCollectionId: String?,
    collectionStatus: ListenCollectionLoadStatus,
    queue: ListenQueueInput,
): Boolean = when (selection) {
    ListenListSelection.Auto -> false
    is ListenListSelection.NativeCollection -> {
        collectionStatus == ListenCollectionLoadStatus.ConfirmedNone ||
            (collectionStatus == ListenCollectionLoadStatus.ConfirmedCollection && currentCollectionId != selection.collectionId)
    }
    is ListenListSelection.SourceQueue -> {
        queue.items.isEmpty() ||
            (selection.queueGeneration > 0L && queue.generation != selection.queueGeneration) ||
            (currentBvid.isNotBlank() && queue.items.none { it.bvid == currentBvid })
    }
}

fun resolveListenEffectiveScope(
    mode: ListenModeInput,
    media: ListenCurrentMedia,
    queue: ListenQueueInput,
    explicit: ListenListSelection = ListenListSelection.Auto,
): ListenEffectiveScope {
    val listenMode = resolveListenPlayMode(mode.loopMode, mode.autoPlayNext, mode.singleTrackPlay)
    val hasQueue = resolveActiveQueueIndex(queue, media.bvid, media.cid) >= 0
    val hasCollection = media.collectionStatus == ListenCollectionLoadStatus.ConfirmedCollection && media.episodes.size > 1
    val collectionPendingOrFailed = media.collectionStatus == ListenCollectionLoadStatus.Loading ||
        media.collectionStatus == ListenCollectionLoadStatus.Failed
    if (mode.audioOnly && explicit is ListenListSelection.NativeCollection) {
        if ((hasCollection && media.collectionId == explicit.collectionId) || collectionPendingOrFailed) {
            return ListenEffectiveScope.NativeCollection
        }
    }
    if (mode.audioOnly && explicit is ListenListSelection.SourceQueue && hasQueue) {
        return ListenEffectiveScope.SourceQueue
    }
    if (queue.launchMode == PlaybackQueueLaunchMode.ExplicitList && hasQueue) {
        return ListenEffectiveScope.SourceQueue
    }
    if (mode.audioOnly && listenMode == ListenPlayMode.ListLoop &&
        queue.launchMode == PlaybackQueueLaunchMode.HistorySingleItem
    ) {
        return when {
            hasCollection || collectionPendingOrFailed -> ListenEffectiveScope.NativeCollection
            hasQueue && queue.autoContinue -> ListenEffectiveScope.SourceQueue
            else -> ListenEffectiveScope.CurrentVideoOnly
        }
    }
    return when {
        hasQueue && queue.autoContinue -> ListenEffectiveScope.SourceQueue
        hasCollection -> ListenEffectiveScope.NativeCollection
        else -> ListenEffectiveScope.CurrentVideoOnly
    }
}

fun resolveListenNaturalEnd(
    mode: ListenModeInput,
    media: ListenCurrentMedia,
    queue: ListenQueueInput,
    explicit: ListenListSelection = ListenListSelection.Auto,
): ListenTrackDecision {
    if (mode.singleTrackPlay) return ListenTrackDecision.Stop
    if (mode.loopMode == 1) return ListenTrackDecision.RepeatSingle
    if (!mode.autoPlayNext) return ListenTrackDecision.Stop
    nextOwnPart(media)?.let { return ListenTrackDecision.PlayPart(it) }
    val loopList = mode.loopMode == 2
    val scope = resolveListenEffectiveScope(mode, media, queue, explicit)
    return when (scope) {
        ListenEffectiveScope.NativeCollection -> resolveCollectionNaturalEnd(media, loopList)
        ListenEffectiveScope.SourceQueue -> resolveQueueNaturalEnd(mode, media, queue, explicit, loopList)
        ListenEffectiveScope.CurrentVideoOnly ->
            if (queue.autoContinue && queue.index >= 0 && queue.loadingMore) ListenTrackDecision.WaitForQueue
            else ListenTrackDecision.Stop
    }
}

fun resolveListenManualStep(
    delta: Int,
    mode: ListenModeInput,
    media: ListenCurrentMedia,
    queue: ListenQueueInput,
    explicit: ListenListSelection = ListenListSelection.Auto,
): ListenTrackDecision {
    if (delta == 0) return ListenTrackDecision.Stop
    stepOwnPart(media, delta)?.let { return ListenTrackDecision.PlayPart(it) }
    val loopList = mode.loopMode == 2
    return when (resolveListenEffectiveScope(mode, media, queue, explicit)) {
        ListenEffectiveScope.NativeCollection -> resolveCollectionStep(media, delta, loopList)
        ListenEffectiveScope.SourceQueue -> resolveQueueStep(delta, mode, media, queue, explicit, loopList)
        ListenEffectiveScope.CurrentVideoOnly -> ListenTrackDecision.Stop
    }
}

fun resolveListenLoopScopeLabel(
    mode: ListenModeInput,
    media: ListenCurrentMedia,
    queue: ListenQueueInput,
    explicit: ListenListSelection = ListenListSelection.Auto,
): String? {
    if (!mode.audioOnly) return null
    if (resolveListenPlayMode(mode.loopMode, mode.autoPlayNext, mode.singleTrackPlay) != ListenPlayMode.ListLoop) {
        return null
    }
    return when (resolveListenEffectiveScope(mode, media, queue, explicit)) {
        ListenEffectiveScope.NativeCollection -> when (media.collectionStatus) {
            ListenCollectionLoadStatus.Loading -> "合集加载中"
            ListenCollectionLoadStatus.Failed -> "合集加载失败"
            else -> media.collectionTitle.ifBlank { "合集" }
        }
        ListenEffectiveScope.SourceQueue -> queue.sourceLabel.ifBlank {
            queue.collectionTitle.ifBlank { defaultQueueOriginLabel(queue.origin) }
        }
        ListenEffectiveScope.CurrentVideoOnly -> if (media.parts.size > 1) "分 P" else null
    }
}

private fun nextOwnPart(media: ListenCurrentMedia): VideoPage? {
    val partIdx = media.parts.indexOfFirst { it.cid == media.cid }
    return if (partIdx >= 0 && partIdx + 1 < media.parts.size) media.parts[partIdx + 1] else null
}

private fun stepOwnPart(media: ListenCurrentMedia, delta: Int): VideoPage? {
    val partIdx = media.parts.indexOfFirst { it.cid == media.cid }
    if (partIdx < 0) return null
    val target = partIdx + delta
    return if (target in media.parts.indices) media.parts[target] else null
}

private fun resolveCollectionNaturalEnd(media: ListenCurrentMedia, loopList: Boolean): ListenTrackDecision =
    when (media.collectionStatus) {
        ListenCollectionLoadStatus.Loading -> ListenTrackDecision.WaitForCollection
        ListenCollectionLoadStatus.Failed -> ListenTrackDecision.StopWithCollectionRetry
        ListenCollectionLoadStatus.ConfirmedNone -> ListenTrackDecision.Stop
        ListenCollectionLoadStatus.ConfirmedCollection -> {
            val epIdx = locateCurrentEpisodeIndex(media.episodes, media.bvid, media.cid)
            when {
                epIdx < 0 -> ListenTrackDecision.ReloadCollection
                epIdx + 1 < media.episodes.size -> ListenTrackDecision.PlayEpisode(media.episodes[epIdx + 1])
                loopList && media.episodes.size > 1 -> ListenTrackDecision.PlayEpisode(media.episodes.first(), restart = true)
                else -> ListenTrackDecision.Stop
            }
        }
    }

private fun resolveCollectionStep(media: ListenCurrentMedia, delta: Int, loopList: Boolean): ListenTrackDecision =
    when (media.collectionStatus) {
        ListenCollectionLoadStatus.Loading -> ListenTrackDecision.WaitForCollection
        ListenCollectionLoadStatus.Failed -> ListenTrackDecision.StopWithCollectionRetry
        ListenCollectionLoadStatus.ConfirmedNone -> ListenTrackDecision.Stop
        ListenCollectionLoadStatus.ConfirmedCollection -> {
            val epIdx = locateCurrentEpisodeIndex(media.episodes, media.bvid, media.cid)
            if (epIdx < 0) return ListenTrackDecision.ReloadCollection
            val target = epIdx + delta
            when {
                target in media.episodes.indices -> ListenTrackDecision.PlayEpisode(media.episodes[target])
                loopList && media.episodes.size > 1 -> ListenTrackDecision.PlayEpisode(
                    if (delta > 0) media.episodes.first() else media.episodes.last(),
                    restart = true,
                )
                else -> ListenTrackDecision.Stop
            }
        }
    }

private fun resolveQueueNaturalEnd(
    mode: ListenModeInput,
    media: ListenCurrentMedia,
    queue: ListenQueueInput,
    explicit: ListenListSelection,
    loopList: Boolean,
): ListenTrackDecision {
    val allowExplicitQueue = (mode.audioOnly && explicit is ListenListSelection.SourceQueue) ||
        queue.launchMode == PlaybackQueueLaunchMode.ExplicitList
    val allowQueue = queue.autoContinue || allowExplicitQueue
    val activeIdx = resolveActiveQueueIndex(queue, media.bvid, media.cid)
    if (allowQueue && activeIdx >= 0) {
        val nextIdx = resolveNextQueueIndex(activeIdx, queue.items.size, loopList, queue.shuffleEnabled, queue.shuffledOrder)
        if (nextIdx != null) return ListenTrackDecision.PlayQueueItem(queue.items[nextIdx], nextIdx)
        if (queue.loadingMore) return ListenTrackDecision.WaitForQueue
    }
    if (!allowExplicitQueue &&
        media.collectionStatus == ListenCollectionLoadStatus.ConfirmedCollection &&
        media.episodes.size > 1
    ) {
        return resolveCollectionNaturalEnd(media, loopList)
    }
    return ListenTrackDecision.Stop
}

private fun resolveQueueStep(
    delta: Int,
    mode: ListenModeInput,
    media: ListenCurrentMedia,
    queue: ListenQueueInput,
    explicit: ListenListSelection,
    loopList: Boolean,
): ListenTrackDecision {
    val allowExplicitQueue = (mode.audioOnly && explicit is ListenListSelection.SourceQueue) ||
        queue.launchMode == PlaybackQueueLaunchMode.ExplicitList
    if (!queue.autoContinue && !allowExplicitQueue) return ListenTrackDecision.Stop
    val activeIdx = resolveActiveQueueIndex(queue, media.bvid, media.cid)
    if (activeIdx < 0) return ListenTrackDecision.Stop
    val target = if (delta > 0) {
        resolveNextQueueIndex(activeIdx, queue.items.size, loopList, queue.shuffleEnabled, queue.shuffledOrder)
    } else {
        resolvePreviousQueueIndex(activeIdx, queue.items.size, loopList, queue.shuffleEnabled, queue.shuffledOrder)
    } ?: return ListenTrackDecision.Stop
    return ListenTrackDecision.PlayQueueItem(queue.items[target], target)
}

private fun defaultQueueOriginLabel(origin: PlaybackQueueOrigin): String = when (origin) {
    PlaybackQueueOrigin.History -> "历史记录"
    PlaybackQueueOrigin.Favorites -> "收藏夹"
    PlaybackQueueOrigin.WatchLater -> "稍后再看"
    PlaybackQueueOrigin.Space -> "全部播放"
    PlaybackQueueOrigin.Playlist -> "歌单"
    PlaybackQueueOrigin.Legacy -> "播放队列"
}
