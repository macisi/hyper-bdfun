package com.aritxonly.bdfun.di

import android.content.Context
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.buildPlaybackPreloadDashSource
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.AutomaticVideoQualitySelector
import com.aritxonly.bdfun.core.domain.PortraitFeedRepository
import com.aritxonly.bdfun.core.domain.VideoPlaybackRepository
import com.aritxonly.bdfun.core.domain.VideoRepository
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls
import com.aritxonly.bdfun.core.domain.selectManualVideoQuality
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.infra.bili.BILI_UA
import com.aritxonly.bdfun.infra.playback.HyperMediaPreloadManager
import com.aritxonly.bdfun.infra.playback.supportsDolbyAudioDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 仅保留下两条的短期结果。正式播放一次性取走，重试仍走正常请求。 */
internal class PortraitPreloader(
    private val context: Context?,
    val feed: PortraitFeedRepository,
    private val upstreamVideo: VideoRepository,
    private val upstreamPlayback: VideoPlaybackRepository,
    private val loadFallback: suspend (VideoStreamRequest) -> String?,
    private val automatic: AutomaticVideoQualitySelector,
    private val audioOnlyDefault: () -> Boolean = { false },
) {
    init {
        context?.let(HyperMediaPreloadManager::init)
    }

    fun repository(): VideoRepository = object : VideoRepository {
        override suspend fun videoDetail(bvid: String) =
            takeDetail(bvid)?.let { Outcome.Success(it) } ?: upstreamVideo.videoDetail(bvid)

        override suspend fun related(bvid: String) = upstreamVideo.related(bvid)

        override suspend fun pgcEpisode(epId: Long, seasonId: Long) =
            upstreamVideo.pgcEpisode(epId, seasonId)
    }

    fun playbackRepository(): VideoPlaybackRepository = object : VideoPlaybackRepository {
        override suspend fun playInfo(request: VideoStreamRequest) =
            takePlay(request)?.let { Outcome.Success(it) } ?: upstreamPlayback.playInfo(request)

        override suspend fun danmaku(cid: Long, durationSec: Int) =
            upstreamPlayback.danmaku(cid, durationSec)

        override suspend fun resumePosition(detail: VideoDetail) =
            upstreamPlayback.resumePosition(detail)
    }

    suspend fun fallback(request: VideoStreamRequest): String? = loadFallback(request)

    private class Entry(val request: VideoStreamRequest, val info: PlayInfo) {
        val created = System.nanoTime()
        var detailUsed = false
    }

    private val entries = linkedMapOf<String, Entry>()
    private val gate = Mutex()
    private val mutablePreviews = kotlinx.coroutines.flow.MutableStateFlow<Map<String, VideoDetail>>(emptyMap())
    val previews: kotlinx.coroutines.flow.StateFlow<Map<String, VideoDetail>> = mutablePreviews

    @Synchronized
    private fun recent(id: String) = entries[id]?.takeIf { System.nanoTime() - it.created < 60_000_000_000L }

    @Synchronized
    fun takeDetail(id: String): VideoDetail? {
        val entry = recent(id)?.takeUnless { it.detailUsed } ?: return null
        entry.detailUsed = true
        return entry.request.detail
    }

    @Synchronized
    fun takePlay(request: VideoStreamRequest): PlayInfo? {
        val id = request.detail.bvid
        val entry = recent(id) ?: return null
        entries.remove(id)
        val saved = entry.request
        return entry.info.takeIf { saved.cid == request.cid && saved.quality == request.quality &&
            saved.codecPreference == request.codecPreference && saved.cdnService == request.cdnService }
    }

    suspend fun warm(
        id: String, cid: Long, quality: Int, codec: String, cdn: String, waitForBuffer: suspend () -> Unit,
    ) = gate.withLock {
        if (context == null) return@withLock
        try {
            val entry = recent(id)?.takeIf {
                val saved = it.request
                (cid <= 0L || saved.cid == cid) && saved.quality == quality &&
                    saved.codecPreference == codec && saved.cdnService == cdn
            } ?: run {
                val detail = (upstreamVideo.videoDetail(id) as? Outcome.Success)?.value ?: return@withLock
                currentCoroutineContext().ensureActive()
                mutablePreviews.value = (mutablePreviews.value - id).toList().takeLast(2).toMap() + (id to detail)
                val page = detail.pages.firstOrNull { it.cid == cid } ?: detail.pages.firstOrNull { it.cid == detail.cid }
                val request = VideoStreamRequest(
                    detail, quality, page?.cid ?: detail.cid,
                    page?.duration?.takeIf { it > 0 } ?: detail.duration, codec, cdn,
                )
                val info = (upstreamPlayback.playInfo(request) as? Outcome.Success)?.value ?: return@withLock
                currentCoroutineContext().ensureActive()
                val result = Entry(request, info)
                synchronized(this) {
                    entries[id] = result
                    while (entries.size > 2) entries.remove(entries.keys.first())
                }
                result
            }
            warmMedia(
                info = entry.info,
                quality = quality,
                bvid = entry.request.detail.bvid,
                cid = entry.request.cid,
                waitForBuffer = waitForBuffer,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 预取失败时让前台按原有策略加载。
        }
    }

    fun buildPlaybackSource(info: PlayInfo, quality: Int, bvid: String, cid: Long): PlaybackSource? {
        if (bvid.isBlank() || cid <= 0L) return null
        val selected = if (quality == 0) {
            automatic.select(info.qualities)
        } else {
            selectManualVideoQuality(info.qualities, quality)
        }
        val urls = resolvePlaybackSourceUrls(selected, info, false, false, supportsDolbyAudioDecoder()) ?: return null
        val audioOnly = audioOnlyDefault()
        if (audioOnly && urls.audioUrl.isNullOrBlank()) return null
        return PlaybackSource(
            videoUrl = urls.videoUrl,
            audioUrl = urls.audioUrl,
            mediaKey = "$bvid:$cid",
            headers = mapOf("Referer" to "https://www.bilibili.com/video/$bvid/"),
            userAgent = BILI_UA,
            autoPlay = false,
            dash = buildPlaybackPreloadDashSource(info, selected, audioOnly),
            videoTarget = selected?.let { com.aritxonly.bdfun.core.application.resolvePlaybackVideoTarget(it) },
            audioOnly = audioOnly,
        )
    }

    suspend fun warmMedia(
        info: PlayInfo,
        quality: Int,
        bvid: String,
        cid: Long,
        waitForBuffer: suspend () -> Unit,
    ) {
        val app = context ?: return
        try {
            val source = buildPlaybackSource(info, quality, bvid, cid) ?: return
            waitForBuffer()
            withContext(Dispatchers.Main.immediate) {
                HyperMediaPreloadManager.preload(app, source.mediaKey.orEmpty(), source)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 预取失败时让前台按原有策略加载。
        }
    }
}
