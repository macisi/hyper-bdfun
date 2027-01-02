package com.aritxonly.bdfun.ui

import android.content.Context
import com.aritxonly.bdfun.core.application.DanmakuSegmentFeed
import com.aritxonly.bdfun.core.application.DownloadQueueStateHolder
import com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder
import com.aritxonly.bdfun.core.domain.BgmRepository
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

/** 聚合扩展能力，确保 [VideoPageDependencies] 构造参数始终在尺寸门禁（<= 12）以内。 */
internal class VideoExtrasDependencies(
    val danmakuFeed: DanmakuSegmentFeed,
    val listenHooks: VideoListenHooks = VideoListenHooks(),
    val bgm: BgmRepository,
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
    private val extras: VideoExtrasDependencies,
) {
    val downloads get() = storage.downloads
    val sentHistory get() = storage.sentHistory
    val danmakuFeed get() = extras.danmakuFeed
    val listenHooks get() = extras.listenHooks
    val bgm get() = extras.bgm
}
