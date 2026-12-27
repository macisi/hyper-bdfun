package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.*

data class BackgroundTrack(
    val detail: VideoDetail,
    val cid: Long,
    val audioUrl: String,
    val playInfo: PlayInfo? = null,
    val requestedQuality: Int? = null,
)

data class BackgroundLoadContext(
    val quality: Int,
    val codec: String,
    val cdn: String,
    val loopMode: Int = 0,
    val audioOnly: Boolean = true,
    val autoPlayNext: Boolean = true,
    val singleTrackPlay: Boolean = false,
    val explicitSelection: ListenListSelection = ListenListSelection.Auto,
    internal val currentBvid: String = "",
) {
    fun toModeInput(): ListenModeInput = ListenModeInput(
        audioOnly = audioOnly,
        loopMode = loopMode,
        autoPlayNext = autoPlayNext,
        singleTrackPlay = singleTrackPlay,
    )
}

/** 后台选集与前台共用同一决策规则，加载成功后再提交队列游标；新请求或退出会使旧请求失效。 */
class BackgroundQueueLoader(
    private val videos: VideoRepository,
    private val playback: VideoPlaybackRepository,
    private val playbackQueue: PlaybackQueueStateHolder = PlaybackQueueStateHolder(),
    private val defaultQualityForNewVideo: (() -> Int)? = null,
) {
    private var revision = 0L
    fun invalidate() { revision++ }

    suspend fun skip(
        detail: VideoDetail,
        cid: Long,
        delta: Int,
        quality: Int,
        codec: String,
        cdn: String,
        loopMode: Int = 0,
    ): BackgroundTrack? = skip(
        detail = detail,
        cid = cid,
        delta = delta,
        ctx = BackgroundLoadContext(quality = quality, codec = codec, cdn = cdn, loopMode = loopMode),
    )

    suspend fun skip(
        detail: VideoDetail,
        cid: Long,
        delta: Int,
        ctx: BackgroundLoadContext,
    ): BackgroundTrack? {
        val media = listenCurrentMediaFromDetail(detail, detail.bvid, cid)
        val decision = resolveListenManualStep(
            delta = delta,
            mode = ctx.toModeInput(),
            media = media,
            queue = playbackQueue.state.value.toListenQueueInput(),
            explicit = ctx.explicitSelection,
        )
        return loadDecision(detail, cid, decision, ctx)
    }

    suspend fun loadDecision(
        detail: VideoDetail,
        cid: Long,
        decision: ListenTrackDecision,
        ctx: BackgroundLoadContext,
    ): BackgroundTrack? {
        val sourceContext = ctx.copy(currentBvid = detail.bvid)
        val version = ++revision
        return when (decision) {
            is ListenTrackDecision.PlayPart -> loadPageTrack(version, detail, decision.page, sourceContext)
            is ListenTrackDecision.PlayEpisode -> loadEpisodeTrack(version, detail, decision.episode, sourceContext)
            is ListenTrackDecision.PlayQueueItem -> {
                val track = loadQueuedVideoTrack(version, decision.item.bvid, decision.trackKey.cid, sourceContext) ?: return null
                if (version != revision) return null
                playbackQueue.commitTarget(decision.trackKey, decision.targetIndex)
                track
            }
            else -> null
        }
    }

    suspend fun reloadDetail(bvid: String): VideoDetail? =
        (videos.videoDetail(bvid) as? Outcome.Success)?.value

    /** 系统媒体中心 / 车载 AVRCP 点选队列某一项直达切歌，并核对稳定曲目标识。 */
    suspend fun selectQueueIndex(
        detail: VideoDetail,
        cid: Long,
        queueIndex: Int,
        quality: Int,
        codec: String,
        cdn: String,
    ): BackgroundTrack? = selectQueueIndex(
        detail = detail,
        cid = cid,
        queueIndex = queueIndex,
        expectedTrackKey = null,
        ctx = BackgroundLoadContext(quality = quality, codec = codec, cdn = cdn, audioOnly = false),
    )

    suspend fun selectQueueIndex(
        detail: VideoDetail,
        cid: Long,
        queueIndex: Int,
        expectedTrackKey: ListenTrackKey?,
        ctx: BackgroundLoadContext,
    ): BackgroundTrack? {
        val sourceContext = ctx.copy(currentBvid = detail.bvid)
        val version = ++revision
        val pages = videoPlaybackPages(detail)
        val queueSnapshot = playbackQueue.state.value
        val media = listenCurrentMediaFromDetail(detail, detail.bvid, cid)
        val effective = buildEffectiveMediaQueue(ctx.toModeInput(), media, pages, queueSnapshot, ctx.explicitSelection)
        val key = expectedTrackKey ?: effective.targetKeys.getOrNull(queueIndex)
        if (effective.scope == ListenEffectiveScope.NativeCollection) {
            val episode = resolveEpisodeTarget(detail.episodes, queueIndex, key) ?: return null
            return loadEpisodeTrack(version, detail, episode, sourceContext)
        }
        if (effective.isCrossVideoQueue) {
            val targetItem = resolveLiveQueueItem(queueSnapshot, queueIndex, key) ?: return null
            val track = loadQueuedVideoTrack(version, targetItem.bvid, key?.cid ?: targetItem.cid, sourceContext) ?: return null
            if (version != revision) return null
            if (key != null) playbackQueue.selectByTrackKey(key) else playbackQueue.commitTargetIndex(targetItem.bvid, queueIndex)
            return track
        }
        val targetPage = resolvePageTarget(pages, queueIndex, key) ?: return null
        return loadPageTrack(version, detail, targetPage, sourceContext)
    }

    /** 只读预解析下一曲音频流，不修改队列游标也不使进行中的用户切歌失效。 */
    suspend fun preloadNextAudioTrack(
        detail: VideoDetail,
        cid: Long,
        quality: Int,
        codec: String,
        cdn: String,
        loopMode: Int = 0,
    ): BackgroundTrack? = preloadNextAudioTrack(
        detail = detail,
        cid = cid,
        ctx = BackgroundLoadContext(quality = quality, codec = codec, cdn = cdn, loopMode = loopMode),
    )

    suspend fun preloadNextAudioTrack(
        detail: VideoDetail,
        cid: Long,
        ctx: BackgroundLoadContext,
    ): BackgroundTrack? {
        val sourceContext = ctx.copy(currentBvid = detail.bvid)
        if (ctx.singleTrackPlay || ctx.loopMode == 1) return null
        val media = listenCurrentMediaFromDetail(detail, detail.bvid, cid)
        val decision = resolveListenNaturalEnd(
            mode = ctx.toModeInput(),
            media = media,
            queue = playbackQueue.state.value.toListenQueueInput(),
            explicit = ctx.explicitSelection,
        )
        return when (decision) {
            is ListenTrackDecision.PlayPart -> loadPageTrackReadOnly(detail, decision.page, sourceContext)
            is ListenTrackDecision.PlayEpisode -> loadEpisodeTrackReadOnly(detail, decision.episode, sourceContext)
            is ListenTrackDecision.PlayQueueItem -> loadQueuedVideoTrackReadOnly(decision.item.bvid, decision.trackKey.cid, sourceContext)
            else -> null
        }
    }

    private suspend fun loadPageTrack(version: Long, detail: VideoDetail, target: VideoPage, ctx: BackgroundLoadContext): BackgroundTrack? {
        val loaded = resolveOwnerDetailForPage(detail, target) ?: return null
        if (version != revision) return null
        return fetchTrackStream(loaded, target.cid, target.duration, ctx)?.takeIf { version == revision }
    }

    private suspend fun loadPageTrackReadOnly(detail: VideoDetail, target: VideoPage, ctx: BackgroundLoadContext): BackgroundTrack? {
        val loaded = resolveOwnerDetailForPage(detail, target) ?: return null
        return fetchTrackStream(loaded, target.cid, target.duration, ctx)
    }

    private suspend fun loadEpisodeTrack(version: Long, detail: VideoDetail, episode: VideoEpisode, ctx: BackgroundLoadContext): BackgroundTrack? {
        val loaded = resolveEpisodeDetail(detail, episode) ?: return null
        if (version != revision) return null
        val targetCid = resolveTargetCid(loaded, episode.cid)
        val duration = loaded.pages.firstOrNull { it.cid == targetCid }?.duration?.takeIf { it > 0 }
            ?: episode.duration.takeIf { it > 0 } ?: loaded.duration
        return fetchTrackStream(loaded, targetCid, duration, ctx)?.takeIf { version == revision }
    }

    private suspend fun loadEpisodeTrackReadOnly(detail: VideoDetail, episode: VideoEpisode, ctx: BackgroundLoadContext): BackgroundTrack? {
        val loaded = resolveEpisodeDetail(detail, episode) ?: return null
        val targetCid = resolveTargetCid(loaded, episode.cid)
        val duration = loaded.pages.firstOrNull { it.cid == targetCid }?.duration?.takeIf { it > 0 }
            ?: episode.duration.takeIf { it > 0 } ?: loaded.duration
        return fetchTrackStream(loaded, targetCid, duration, ctx)
    }

    private suspend fun loadQueuedVideoTrack(version: Long, bvid: String, preferredCid: Long, ctx: BackgroundLoadContext): BackgroundTrack? {
        val loaded = (videos.videoDetail(bvid) as? Outcome.Success)?.value ?: return null
        if (version != revision) return null
        val targetCid = resolveTargetCid(loaded, preferredCid)
        if (targetCid <= 0L) return null
        val duration = loaded.pages.firstOrNull { it.cid == targetCid }?.duration ?: loaded.duration
        return fetchTrackStream(loaded, targetCid, duration, ctx)?.takeIf { version == revision }
    }

    private suspend fun loadQueuedVideoTrackReadOnly(bvid: String, preferredCid: Long, ctx: BackgroundLoadContext): BackgroundTrack? {
        val loaded = (videos.videoDetail(bvid) as? Outcome.Success)?.value ?: return null
        val targetCid = resolveTargetCid(loaded, preferredCid)
        if (targetCid <= 0L) return null
        val duration = loaded.pages.firstOrNull { it.cid == targetCid }?.duration ?: loaded.duration
        return fetchTrackStream(loaded, targetCid, duration, ctx)
    }

    private suspend fun resolveOwnerDetailForPage(detail: VideoDetail, target: VideoPage): VideoDetail? {
        val episode = detail.episodes.firstOrNull { it.cid == target.cid }
        return if (episode != null && episode.bvid.isNotBlank() && episode.bvid != detail.bvid) {
            (videos.videoDetail(episode.bvid) as? Outcome.Success)?.value
        } else detail
    }

    private suspend fun resolveEpisodeDetail(detail: VideoDetail, episode: VideoEpisode): VideoDetail? = when {
        detail.isPgc && episode.epId > 0L -> (videos.pgcEpisode(episode.epId) as? Outcome.Success)?.value
        episode.bvid.isNotBlank() && episode.bvid != detail.bvid -> (videos.videoDetail(episode.bvid) as? Outcome.Success)?.value
        else -> detail
    }

    private suspend fun fetchTrackStream(detail: VideoDetail, cid: Long, duration: Int, ctx: BackgroundLoadContext): BackgroundTrack? {
        val quality = defaultQualityForNewVideo?.let {
            resolveVideoQualityForTarget(ctx.currentBvid, detail.bvid, ctx.quality, it)
        } ?: ctx.quality
        val result = playback.playInfo(VideoStreamRequest(detail, quality, cid, duration, ctx.codec, ctx.cdn))
        val info = (result as? Outcome.Success)?.value ?: return null
        val audio = info.audioUrl ?: info.fallbackUrl ?: info.qualities.firstOrNull()?.videoUrl ?: return null
        return BackgroundTrack(detail, cid, audio, info, requestedQuality = quality)
    }

    private fun resolveTargetCid(loaded: VideoDetail, preferredCid: Long): Long =
        preferredCid.takeIf { cid -> cid > 0L && loaded.pages.any { it.cid == cid } }
            ?: loaded.cid.takeIf { it > 0L }
            ?: loaded.pages.firstOrNull()?.cid
            ?: 0L

    private fun resolveLiveQueueItem(queue: PlaybackQueueState, index: Int, key: ListenTrackKey?): VideoItem? =
        if (key != null && key.bvid.isNotBlank()) queue.items.firstOrNull { key.matches(it.bvid, it.cid) }
        else queue.items.getOrNull(index)

    private fun resolveEpisodeTarget(episodes: List<VideoEpisode>, index: Int, key: ListenTrackKey?): VideoEpisode? =
        if (key != null && key.bvid.isNotBlank()) episodes.firstOrNull { key.matches(it.bvid, it.cid) }
        else episodes.getOrNull(index)

    private fun resolvePageTarget(pages: List<VideoPage>, index: Int, key: ListenTrackKey?): VideoPage? =
        if (key != null && key.cid > 0L) pages.firstOrNull { it.cid == key.cid }
        else pages.getOrNull(index)
}
