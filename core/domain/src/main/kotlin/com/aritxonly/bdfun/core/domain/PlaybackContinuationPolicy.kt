package com.aritxonly.bdfun.core.domain

/** 一个视频播完之后往哪走。 */
enum class PlaybackContinuation {
    /** 单集循环：重播当前这一集。 */
    RepeatSingle,

    /** 切到同一播放列表里的下一项（分 P 或合集里的下一个稿件）。 */
    NextPage,

    /** 切到来源列表（稍后再看 / 历史 / 收藏夹…）里的下一个视频。 */
    NextInQueue,

    /** 来源列表正在加载，等待结果后再决定是否回退。 */
    WaitForQueue,

    /** 合集已经放到最后一集，回到合集的第一集重新循环。 */
    RestartCollection,

    /** 什么都不做，停在播完的状态。 */
    Stop,
}

/** 「听视频」播放模式。 */
enum class ListenPlayMode(val label: String) {
    /** 顺序播放：播完本视频（含分 P / 来源队列）后停止，不循环合集。 */
    Sequential("顺序播放"),

    /** 单曲播放：播完当前这一集（或当前分 P）即停止，不切下一集也不循环。 */
    SinglePlay("单曲播放"),

    /** 单曲循环：重复播放当前这一集。 */
    SingleLoop("单曲循环"),

    /** 列表循环：播完当前稿件后继续来源队列或循环合集。 */
    ListLoop("列表循环"),
}

fun resolveListenPlayMode(
    loopMode: Int,
    autoPlayNext: Boolean,
    singleTrackPlay: Boolean,
): ListenPlayMode = when {
    singleTrackPlay -> ListenPlayMode.SinglePlay
    loopMode == 1 -> ListenPlayMode.SingleLoop
    !autoPlayNext -> ListenPlayMode.SinglePlay
    loopMode == 2 -> ListenPlayMode.ListLoop
    else -> ListenPlayMode.Sequential
}

fun nextListenPlayMode(current: ListenPlayMode): ListenPlayMode = when (current) {
    ListenPlayMode.Sequential -> ListenPlayMode.SinglePlay
    ListenPlayMode.SinglePlay -> ListenPlayMode.SingleLoop
    ListenPlayMode.SingleLoop -> ListenPlayMode.ListLoop
    ListenPlayMode.ListLoop -> ListenPlayMode.Sequential
}

/**
 * 单集循环独立于自动连播；听视频「单曲播放」优先级最高，播完当前集即停止。
 * 开启自动连播后，先播完同一稿件的分 P，再接着播来源列表。来源列表耗尽后才按合集顺序续播。
 *
 * @param hasNextPage 分 P 或合集里还有下一项
 * @param hasNextPart 下一项仍是同一稿件的分 P（合集条目不算）
 * @param hasNextInQueue 来源列表里还有下一个视频
 * @param hasCollection 当前视频带合集，且 [hasNextPage] 为 false 时说明合集已经放到末尾
 * @param singleTrackPlay 为 true 时强制在当前曲目播完后停止（不循环、不切下一集）
 */
fun playbackContinuation(
    loopMode: Int,
    autoPlayNext: Boolean,
    hasNextPage: Boolean,
    hasNextPart: Boolean,
    hasNextInQueue: Boolean,
    hasCollection: Boolean,
    queueLoading: Boolean = false,
    singleTrackPlay: Boolean = false,
): PlaybackContinuation = when {
    singleTrackPlay -> PlaybackContinuation.Stop
    loopMode == 1 -> PlaybackContinuation.RepeatSingle
    !autoPlayNext -> PlaybackContinuation.Stop
    hasNextPart -> PlaybackContinuation.NextPage
    hasNextInQueue -> PlaybackContinuation.NextInQueue
    queueLoading -> PlaybackContinuation.WaitForQueue
    hasNextPage -> PlaybackContinuation.NextPage
    loopMode == 2 && hasCollection -> PlaybackContinuation.RestartCollection
    else -> PlaybackContinuation.Stop
}

/**
 * 播放源准备好后是否自动起播。
 *
 * 进页自动播放设置只约束首次进入；播完自动续播触发的切换必须起播一次，不受该设置影响。
 */
fun shouldAutoStartPlayback(entryAutoPlay: Boolean, continuing: Boolean): Boolean =
    entryAutoPlay || continuing

/** 生成随机播放序列：若 [currentIndex] 有效则置首位，其余下标打乱避免切换随机后立即重播当前曲目。 */
fun buildShuffledOrder(
    size: Int,
    currentIndex: Int,
    random: kotlin.random.Random = kotlin.random.Random,
): List<Int> {
    if (size <= 0) return emptyList()
    if (size == 1) return listOf(0)
    val anchor = currentIndex.takeIf { it in 0 until size }
    val rest = (0 until size).filter { it != anchor }.shuffled(random)
    return if (anchor != null) listOf(anchor) + rest else rest
}

/** 计算队列下一曲下标：同时支持顺序播放、随机播放序列与列表循环末端回环。 */
fun resolveNextQueueIndex(
    currentIndex: Int,
    itemCount: Int,
    loopList: Boolean,
    shuffleEnabled: Boolean,
    shuffledOrder: List<Int>,
): Int? {
    if (itemCount <= 0 || currentIndex !in 0 until itemCount) return null
    if (shuffleEnabled && shuffledOrder.size == itemCount) {
        val pos = shuffledOrder.indexOf(currentIndex)
        if (pos < 0) return null
        val nextPos = pos + 1
        return when {
            nextPos < shuffledOrder.size -> shuffledOrder[nextPos]
            loopList && itemCount > 1 -> shuffledOrder.first()
            loopList -> currentIndex
            else -> null
        }
    }
    val next = currentIndex + 1
    return when {
        next < itemCount -> next
        loopList -> 0
        else -> null
    }
}

/** 计算队列上一曲下标：同时支持顺序播放、随机播放序列与列表循环首端回环。 */
fun resolvePreviousQueueIndex(
    currentIndex: Int,
    itemCount: Int,
    loopList: Boolean,
    shuffleEnabled: Boolean,
    shuffledOrder: List<Int>,
): Int? {
    if (itemCount <= 0 || currentIndex !in 0 until itemCount) return null
    if (shuffleEnabled && shuffledOrder.size == itemCount) {
        val pos = shuffledOrder.indexOf(currentIndex)
        if (pos < 0) return null
        val prevPos = pos - 1
        return when {
            prevPos >= 0 -> shuffledOrder[prevPos]
            loopList && itemCount > 1 -> shuffledOrder.last()
            loopList -> currentIndex
            else -> null
        }
    }
    val prev = currentIndex - 1
    return when {
        prev >= 0 -> prev
        loopList -> itemCount - 1
        else -> null
    }
}
