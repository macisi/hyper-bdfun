package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CoroutineScope

/** 仓储由组装壳提供；每次创建独立页面或详情会话，不保存页面或平台对象。 */
class VideoStateFactory(
    private val entries: VideoEntryRepository,
    private val videos: VideoRepository,
    private val playback: VideoPlaybackRepository,
    private val metadata: VideoMetadataRepository,
    private val actions: VideoActionsRepository,
    private val history: PlaybackHistoryRepository,
    private val sponsors: SponsorRepository,
) {
    /** 创建视频入口态持有者。 */
    fun entry(snapshot: VideoItem?) = VideoEntryStateHolder(entries, snapshot)

    internal fun detail(related: List<VideoItem>) = VideoDetailStateHolder(videos, related, playback)
    internal fun interaction() = VideoInteractionStateHolder(actions)
    internal fun metadata() = VideoMetadataStateHolder(metadata)

    /** 创建视频详情统一会话模块。 */
    fun session(
        request: VideoDetailLaunchRequest,
        dependencies: VideoDetailSessionDependencies,
        scope: CoroutineScope,
    ): VideoDetailSession = VideoDetailSession(
        detailHolder = detail(dependencies.readCache.related(request.video.bvid).orEmpty()),
        interactionHolder = interaction(),
        metadataHolder = metadata(),
        launchRequest = request,
        initialDependencies = dependencies,
        parentScope = scope,
    )

    /** 创建竖屏预加载阶段的详情会话；进入正式详情页后过继宿主依赖。 */
    fun portraitSession(
        video: VideoItem,
        scope: CoroutineScope,
        initialRelated: List<VideoItem> = emptyList(),
    ): VideoDetailSession = VideoDetailSession(
        detailHolder = detail(initialRelated),
        interactionHolder = interaction(),
        metadataHolder = metadata(),
        launchRequest = VideoDetailLaunchRequest(video = video),
        initialDependencies = null,
        parentScope = scope,
    )

    /** 创建播放历史与 SponsorBlock 追踪持有者。 */
    fun tracking() = PlaybackTrackingStateHolder(history, sponsors)
}
