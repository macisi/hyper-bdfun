package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.core.application.DanmakuSegmentFeed
import com.aritxonly.bdfun.core.domain.BgmRepository
import com.aritxonly.bdfun.core.domain.FeedPageRepository
import com.aritxonly.bdfun.core.domain.TopicRepository
import com.aritxonly.bdfun.feature.topic.application.TopicStateHolder
import com.aritxonly.bdfun.ui.CommentDependencies
import com.aritxonly.bdfun.ui.PortraitDependencies
import com.aritxonly.bdfun.ui.VideoExtrasDependencies
import com.aritxonly.bdfun.ui.VideoListenHooks
import com.aritxonly.bdfun.ui.VideoPageDependencies
import com.aritxonly.bdfun.ui.VideoStorageDependencies

internal fun createTopicStateHolder(
    topicId: Long,
    initialName: String,
    topicRepository: TopicRepository,
    feedRepository: FeedPageRepository,
    isLoggedIn: () -> Boolean,
    isOwnerValid: () -> Boolean,
): TopicStateHolder = TopicStateHolder(
    topicId = topicId,
    initialName = initialName,
    topicRepository = topicRepository,
    feedRepository = feedRepository,
    isLoggedIn = isLoggedIn,
    isOwnerValid = isOwnerValid,
)

internal fun createVideoPageDependencies(
    container: AppContainer,
    danmakuFeed: DanmakuSegmentFeed,
    bgmRepository: BgmRepository,
    commentFactory: () -> CommentDependencies,
    log: (String, String) -> Unit,
): VideoPageDependencies = VideoPageDependencies(
    controllers = container.videoStateFactory,
    portrait = PortraitDependencies(container.portraitPreloader),
    progress = container.playbackProgress,
    storage = VideoStorageDependencies(
        { checkNotNull(container.videoCache) { "视频下载存储尚未初始化" } },
        { checkNotNull(container.sentHistory) { "发送记录存储尚未初始化" } },
    ),
    background = container.backgroundPlayback,
    queue = container.playbackQueue,
    localCollection = container.localVideoCollection,
    createPlayback = container::createPlaybackController,
    log = log,
    comments = commentFactory(),
    extras = VideoExtrasDependencies(
        danmakuFeed = danmakuFeed,
        listenHooks = VideoListenHooks(
            clearListSelection = { container.listenMusic.clearListenListSelection() },
            requestNextEntryAudioOnly = { container.listenMusic.requestNextEntryAudioOnly() },
        ),
        bgm = bgmRepository,
    ),
)
