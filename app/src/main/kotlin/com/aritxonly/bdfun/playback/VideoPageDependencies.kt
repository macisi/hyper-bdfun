package com.aritxonly.bdfun.ui

import android.content.Context
import com.aritxonly.bdfun.core.application.DownloadQueueStateHolder
import com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder
import com.aritxonly.bdfun.core.domain.PlaybackProgressRepository
import com.aritxonly.bdfun.core.domain.SentHistoryRepository
import com.aritxonly.bdfun.feature.video.application.VideoStateFactory
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

internal class PortraitDependencies(
    val preloader: com.aritxonly.bdfun.di.PortraitPreloader,
)

internal class VideoStorageDependencies(
    private val downloadsProvider: () -> DownloadQueueStateHolder,
    private val sentHistoryProvider: () -> SentHistoryRepository,
) {
    val downloads get() = downloadsProvider()
    val sentHistory get() = sentHistoryProvider()
}

internal class VideoListenHooks(
    val clearListSelection: () -> Unit = {},
    val requestNextEntryAudioOnly: () -> Unit = {},
)

/** 原生接缝由app组装，页面只使用当前显式依赖；延迟读取保持原初始化时机。 */
internal class VideoPageDependencies(
    val controllers: VideoStateFactory,
    val portrait: PortraitDependencies,
    val progress: PlaybackProgressRepository,
    private val storage: VideoStorageDependencies,
    val background: BackgroundPlaybackStateHolder,
    val queue: PlaybackQueueStateHolder,
    val localCollection: com.aritxonly.bdfun.core.application.LocalVideoCollectionStateHolder,
    val createPlayback: (Context, Int) -> VideoPlaybackPlatform,
    val log: (String, String) -> Unit,
    val comments: CommentDependencies,
    /** 分段弹幕窗口：播放推进时按需补齐当前段前后。 */
    val danmakuFeed: com.aritxonly.bdfun.core.application.DanmakuSegmentFeed,
    val listenHooks: VideoListenHooks = VideoListenHooks(),
) {
    val downloads get() = storage.downloads
    val sentHistory get() = storage.sentHistory
}
