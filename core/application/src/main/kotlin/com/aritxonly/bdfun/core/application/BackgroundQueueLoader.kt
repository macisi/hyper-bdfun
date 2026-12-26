package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.*

data class BackgroundTrack(
    val detail: VideoDetail,
    val cid: Long,
    val audioUrl: String,
    val playInfo: PlayInfo? = null,
)

/** 后台选集同时打通「同稿件分 P / 合集」与「跨稿件待播队列」；新选集/退出会使旧请求失效。 */
class BackgroundQueueLoader(
    private val videos: VideoRepository,
    private val playback: VideoPlaybackRepository,
    private val playbackQueue: PlaybackQueueStateHolder = PlaybackQueueStateHolder(),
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
    ): BackgroundTrack? {
        val version = ++revision
        val pages = videoPlaybackPages(detail)
        val index = pages.indexOfFirst { it.cid == cid }
        val target = if (index >= 0) pages.getOrNull(index + delta) else null
        if (target != null) {
            return loadPageTrack(version, detail, target, quality, codec, cdn)
        }
        val queued = when {
            delta > 0 -> playbackQueue.next(loopList = loopMode == 2)
            delta < 0 -> playbackQueue.previous(loopList = loopMode == 2)
            else -> null
        } ?: return null
        return loadQueuedVideoTrack(version, queued.bvid, quality, codec, cdn)
    }

    /** 系统媒体中心 / 车载 AVRCP 点选队列某一项直达切歌。 */
    suspend fun selectQueueIndex(
        detail: VideoDetail,
        cid: Long,
        queueIndex: Int,
        quality: Int,
        codec: String,
        cdn: String,
    ): BackgroundTrack? {
        val version = ++revision
        val pages = videoPlaybackPages(detail)
        val effective = buildEffectiveMediaQueue(pages, cid, playbackQueue.state.value, detail.bvid)
        return if (effective.isCrossVideoQueue) {
            val targetItem = playbackQueue.playAt(queueIndex) ?: return null
            loadQueuedVideoTrack(version, targetItem.bvid, quality, codec, cdn)
        } else {
            val targetPage = pages.getOrNull(queueIndex) ?: return null
            loadPageTrack(version, detail, targetPage, quality, codec, cdn)
        }
    }

    /** 只读预解析下一曲音频流，不修改队列游标也不使进行中的用户切歌失效。 */
    suspend fun preloadNextAudioTrack(
        detail: VideoDetail,
        cid: Long,
        quality: Int,
        codec: String,
        cdn: String,
        loopMode: Int = 0,
    ): BackgroundTrack? {
        val pages = videoPlaybackPages(detail)
        val index = pages.indexOfFirst { it.cid == cid }
        val targetPage = if (index >= 0) pages.getOrNull(index + 1) else null
        if (targetPage != null) {
            val episode = detail.episodes.firstOrNull { it.cid == targetPage.cid }
            val loaded = if (episode != null && episode.bvid.isNotBlank() && episode.bvid != detail.bvid) {
                (videos.videoDetail(episode.bvid) as? Outcome.Success)?.value ?: return null
            } else detail
            val info = (playback.playInfo(VideoStreamRequest(loaded, quality, targetPage.cid, targetPage.duration, codec, cdn))
                as? Outcome.Success)?.value ?: return null
            val audio = info.audioUrl ?: info.fallbackUrl ?: info.qualities.firstOrNull()?.videoUrl ?: return null
            return BackgroundTrack(loaded, targetPage.cid, audio, info)
        }
        val queued = playbackQueue.peekNext(loopList = loopMode == 2) ?: return null
        val loaded = (videos.videoDetail(queued.bvid) as? Outcome.Success)?.value ?: return null
        val targetCid = loaded.cid.takeIf { it > 0L } ?: loaded.pages.firstOrNull()?.cid ?: return null
        val targetDuration = loaded.pages.firstOrNull { it.cid == targetCid }?.duration ?: loaded.duration
        val info = (playback.playInfo(VideoStreamRequest(loaded, quality, targetCid, targetDuration, codec, cdn))
            as? Outcome.Success)?.value ?: return null
        val audio = info.audioUrl ?: info.fallbackUrl ?: info.qualities.firstOrNull()?.videoUrl ?: return null
        return BackgroundTrack(loaded, targetCid, audio, info)
    }

    private suspend fun loadPageTrack(
        version: Long,
        detail: VideoDetail,
        target: VideoPage,
        quality: Int,
        codec: String,
        cdn: String,
    ): BackgroundTrack? {
        val episode = detail.episodes.firstOrNull { it.cid == target.cid }
        val loaded = if (episode != null && episode.bvid.isNotBlank() && episode.bvid != detail.bvid) {
            (videos.videoDetail(episode.bvid) as? Outcome.Success)?.value ?: return null
        } else detail
        if (version != revision) return null
        val result = playback.playInfo(VideoStreamRequest(loaded, quality, target.cid, target.duration, codec, cdn))
        if (version != revision) return null
        val info = (result as? Outcome.Success)?.value ?: return null
        val audio = info.audioUrl ?: info.fallbackUrl ?: info.qualities.firstOrNull()?.videoUrl ?: return null
        return BackgroundTrack(loaded, target.cid, audio, info)
    }

    private suspend fun loadQueuedVideoTrack(
        version: Long,
        bvid: String,
        quality: Int,
        codec: String,
        cdn: String,
    ): BackgroundTrack? {
        val loaded = (videos.videoDetail(bvid) as? Outcome.Success)?.value ?: return null
        if (version != revision) return null
        val targetCid = loaded.cid.takeIf { it > 0L } ?: loaded.pages.firstOrNull()?.cid ?: return null
        val duration = loaded.pages.firstOrNull { it.cid == targetCid }?.duration ?: loaded.duration
        val result = playback.playInfo(VideoStreamRequest(loaded, quality, targetCid, duration, codec, cdn))
        if (version != revision) return null
        val info = (result as? Outcome.Success)?.value ?: return null
        val audio = info.audioUrl ?: info.fallbackUrl ?: info.qualities.firstOrNull()?.videoUrl ?: return null
        return BackgroundTrack(loaded, targetCid, audio, info)
    }
}
