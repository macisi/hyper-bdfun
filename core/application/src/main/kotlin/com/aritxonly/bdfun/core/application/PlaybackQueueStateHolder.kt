package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.ListenQueueInput
import com.aritxonly.bdfun.core.domain.ListenTrackKey
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.domain.buildShuffledOrder
import com.aritxonly.bdfun.core.domain.resolveNextQueueIndex
import com.aritxonly.bdfun.core.domain.resolvePreviousQueueIndex
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlaybackQueueState(
    val items: List<VideoItem> = emptyList(),
    val index: Int = -1,
    /**
     * 非空表示这批视频需要在本地被当成一个合集：例如从稍后再看进入时，
     * 视频页会用它生成合成合集，选集/连播都走合集系统。
     */
    val collectionTitle: String = "",
    val autoContinue: Boolean = true,
    val loadingMore: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val shuffledOrder: List<Int> = emptyList(),
    val sourceLabel: String = "",
    val origin: PlaybackQueueOrigin = PlaybackQueueOrigin.Legacy,
    val launchMode: PlaybackQueueLaunchMode = PlaybackQueueLaunchMode.Default,
    val generation: Long = 0L,
)

fun PlaybackQueueState.toListenQueueInput(): ListenQueueInput = ListenQueueInput(
    items = items,
    index = index,
    origin = origin,
    launchMode = launchMode,
    autoContinue = autoContinue,
    loadingMore = loadingMore,
    shuffleEnabled = shuffleEnabled,
    shuffledOrder = shuffledOrder,
    sourceLabel = sourceLabel,
    collectionTitle = collectionTitle,
    generation = generation,
)

/** 收藏/历史/稍后再看的队列由进程容器持有，支持顺序/随机/循环与队列编辑。 */
class PlaybackQueueStateHolder {
    private val mutableState = MutableStateFlow(PlaybackQueueState())
    private var generation = 0L
    val state = mutableState.asStateFlow()

    fun set(list: List<VideoItem>, bvid: String, collectionTitle: String = "") =
        set(list, bvid, collectionTitle, true, "")

    fun set(list: List<VideoItem>, bvid: String, collectionTitle: String, autoContinue: Boolean) =
        set(list, bvid, collectionTitle, autoContinue, "")

    fun set(
        list: List<VideoItem>,
        bvid: String,
        collectionTitle: String,
        autoContinue: Boolean,
        sourceLabel: String,
    ) = set(list, bvid, collectionTitle, autoContinue, sourceLabel, PlaybackQueueOrigin.Legacy, PlaybackQueueLaunchMode.Default)

    @Synchronized
    fun set(
        list: List<VideoItem>,
        bvid: String,
        collectionTitle: String,
        autoContinue: Boolean,
        sourceLabel: String,
        origin: PlaybackQueueOrigin,
        launchMode: PlaybackQueueLaunchMode = PlaybackQueueLaunchMode.Default,
    ) {
        generation++
        val snapshot = list.toList()
        val index = snapshot.indexOfFirst { it.bvid == bvid }
        val shuffle = state.value.shuffleEnabled
        val order = if (shuffle) buildShuffledOrder(snapshot.size, index) else emptyList()
        mutableState.value = PlaybackQueueState(
            items = snapshot,
            index = index,
            collectionTitle = collectionTitle,
            autoContinue = autoContinue,
            loadingMore = false,
            shuffleEnabled = shuffle,
            shuffledOrder = order,
            sourceLabel = sourceLabel,
            origin = origin,
            launchMode = launchMode,
            generation = generation,
        )
    }

    @Synchronized fun generation(): Long = generation

    @Synchronized fun setLoadingMore(generation: Long, loading: Boolean) {
        if (this.generation == generation) mutableState.value = state.value.copy(loadingMore = loading)
    }

    @Synchronized fun replaceItems(generation: Long, items: List<VideoItem>): Boolean {
        if (this.generation != generation) return false
        val current = state.value
        val bvid = current.items.getOrNull(current.index)?.bvid ?: return false
        val index = items.indexOfFirst { it.bvid == bvid }
        if (index < 0) return false
        val snapshot = items.toList()
        val order = if (current.shuffleEnabled) buildShuffledOrder(snapshot.size, index) else emptyList()
        mutableState.value = current.copy(items = snapshot, index = index, shuffledOrder = order)
        return true
    }

    fun contains(bvid: String): Boolean = state.value.items.any { it.bvid == bvid }

    @Synchronized fun select(bvid: String) {
        val current = state.value
        val index = current.items.indexOfFirst { it.bvid == bvid }
        if (index >= 0) {
            val order = if (current.shuffleEnabled && current.shuffledOrder.size != current.items.size) {
                buildShuffledOrder(current.items.size, index)
            } else {
                current.shuffledOrder
            }
            mutableState.value = current.copy(index = index, shuffledOrder = order)
        }
    }

    @Synchronized fun setShuffleEnabled(enabled: Boolean): Boolean {
        val current = state.value
        if (current.shuffleEnabled == enabled) return enabled
        val order = if (enabled) buildShuffledOrder(current.items.size, current.index) else emptyList()
        mutableState.value = current.copy(shuffleEnabled = enabled, shuffledOrder = order)
        return enabled
    }

    @Synchronized fun toggleShuffle(): Boolean = setShuffleEnabled(!state.value.shuffleEnabled)

    @Synchronized fun moveItem(from: Int, to: Int): Boolean {
        val current = state.value
        if (from == to || from !in current.items.indices || to !in current.items.indices) return false
        generation++
        val list = current.items.toMutableList()
        val moved = list.removeAt(from)
        list.add(to, moved)
        val nextIndex = when {
            current.index < 0 -> -1
            current.index == from -> to
            from < to && current.index in (from + 1)..to -> current.index - 1
            to < from && current.index in to until from -> current.index + 1
            else -> current.index
        }
        val order = if (current.shuffleEnabled) buildShuffledOrder(list.size, nextIndex) else emptyList()
        mutableState.value = current.copy(items = list, index = nextIndex, shuffledOrder = order)
        return true
    }

    @Synchronized fun removeAt(targetIndex: Int): Boolean {
        val current = state.value
        if (targetIndex !in current.items.indices) return false
        generation++
        val list = current.items.toMutableList()
        list.removeAt(targetIndex)
        val nextIndex = when {
            list.isEmpty() -> -1
            current.index < 0 -> -1
            current.index == targetIndex -> targetIndex.coerceAtMost(list.lastIndex)
            current.index > targetIndex -> current.index - 1
            else -> current.index
        }
        val order = if (current.shuffleEnabled) buildShuffledOrder(list.size, nextIndex) else emptyList()
        mutableState.value = current.copy(items = list, index = nextIndex, shuffledOrder = order)
        return true
    }

    @Synchronized fun commitTarget(key: ListenTrackKey, preferredIndex: Int = -1): VideoItem? {
        if (key.bvid.isBlank()) return null
        val current = state.value
        val resolvedIndex = when {
            preferredIndex in current.items.indices &&
                key.matches(current.items[preferredIndex].bvid, current.items[preferredIndex].cid) -> preferredIndex
            key.cid > 0L -> current.items.indexOfFirst { it.bvid == key.bvid && it.cid == key.cid }
                .takeIf { it >= 0 }
                ?: current.items.indexOfFirst { it.bvid == key.bvid && it.cid <= 0L }
            else -> current.items.indexOfFirst { it.bvid == key.bvid }
        }
        if (resolvedIndex < 0) return null
        val order = if (current.shuffleEnabled && current.shuffledOrder.size != current.items.size) {
            buildShuffledOrder(current.items.size, resolvedIndex)
        } else {
            current.shuffledOrder
        }
        mutableState.value = current.copy(index = resolvedIndex, shuffledOrder = order)
        return current.items[resolvedIndex]
    }

    @Synchronized fun commitTargetIndex(expectedBvid: String, preferredIndex: Int = -1): VideoItem? =
        commitTarget(ListenTrackKey(expectedBvid), preferredIndex)

    @Synchronized fun selectByTrackKey(key: ListenTrackKey): VideoItem? {
        if (key.bvid.isBlank()) return null
        val current = state.value
        val matchedIndex = if (key.cid > 0L) {
            current.items.indexOfFirst { it.bvid == key.bvid && it.cid == key.cid }
                .takeIf { it >= 0 }
                ?: current.items.indexOfFirst { it.bvid == key.bvid }
        } else {
            current.items.indexOfFirst { it.bvid == key.bvid }
        }
        if (matchedIndex < 0) return null
        return playAt(matchedIndex)
    }

    @Synchronized fun playAt(targetIndex: Int): VideoItem? {
        val current = state.value
        val target = current.items.getOrNull(targetIndex) ?: return null
        val order = if (current.shuffleEnabled && current.shuffledOrder.size != current.items.size) {
            buildShuffledOrder(current.items.size, targetIndex)
        } else {
            current.shuffledOrder
        }
        mutableState.value = current.copy(index = targetIndex, shuffledOrder = order)
        return target
    }

    fun hasNext(loopList: Boolean = false): Boolean = nextIndexFor(state.value, loopList) != null

    fun hasPrevious(loopList: Boolean = false): Boolean = previousIndexFor(state.value, loopList) != null

    @Synchronized fun peekNext(loopList: Boolean = false): VideoItem? {
        val current = state.value
        val nextIdx = nextIndexFor(current, loopList) ?: return null
        return current.items.getOrNull(nextIdx)
    }

    @Synchronized fun next(loopList: Boolean = false): VideoItem? {
        val before = state.value
        val nextIdx = nextIndexFor(before, loopList) ?: return null
        mutableState.value = before.copy(index = nextIdx)
        return before.items[nextIdx]
    }

    @Synchronized fun previous(loopList: Boolean = false): VideoItem? {
        val before = state.value
        val prevIdx = previousIndexFor(before, loopList) ?: return null
        mutableState.value = before.copy(index = prevIdx)
        return before.items[prevIdx]
    }

    private fun nextIndexFor(state: PlaybackQueueState, loopList: Boolean): Int? {
        if (!state.autoContinue) return null
        return resolveNextQueueIndex(
            currentIndex = state.index,
            itemCount = state.items.size,
            loopList = loopList,
            shuffleEnabled = state.shuffleEnabled,
            shuffledOrder = state.shuffledOrder,
        )
    }

    private fun previousIndexFor(state: PlaybackQueueState, loopList: Boolean): Int? {
        if (!state.autoContinue) return null
        return resolvePreviousQueueIndex(
            currentIndex = state.index,
            itemCount = state.items.size,
            loopList = loopList,
            shuffleEnabled = state.shuffleEnabled,
            shuffledOrder = state.shuffledOrder,
        )
    }

    @Synchronized fun clear() {
        generation++
        mutableState.value = PlaybackQueueState()
    }
}
