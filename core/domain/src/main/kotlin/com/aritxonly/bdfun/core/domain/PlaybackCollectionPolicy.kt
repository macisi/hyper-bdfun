package com.aritxonly.bdfun.core.domain

/** 视频进入播放时所在的来源列表。 */
enum class PlaybackCollectionSource {
    Likes, Favorites, History, WatchLater
}

/** 历史记录是观看进度快照，不是可连续消费的列表，因此不进入自动续播。 */
fun PlaybackCollectionSource.supportsAutoContinue(): Boolean =
    this != PlaybackCollectionSource.History
