package com.aritxonly.bdfun.di

import android.content.Context
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.buildPlaybackPreloadDashSource
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls
import com.aritxonly.bdfun.core.domain.selectManualVideoQuality
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.infra.bili.BiliBackend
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
    private val context: Context?, private val api: BiliBackend,
    private val automatic: com.aritxonly.bdfun.core.domain.AutomaticVideoQualitySelector,
    private val audioOnlyDefault: () -> Boolean = { false },
) {
    init {
        context?.let(HyperMediaPreloadManager::init)
    }

    val feed = com.aritxonly.bdfun.infra.bili.BiliPortraitFeedRepository(api)

    fun repository() = com.aritxonly.bdfun.infra.bili.BiliVideoRepository(
        { takeDetail(it) ?: api.view(it) }, api::related, api::pgcVideoDetail,
    )

    suspend fun play(request: VideoStreamRequest) = takePlay(request) ?: api.playInfo(
        request.detail, request.quality, request.cid, request.durationSec, request.codecPreference, request.cdnService,
    )

    suspend fun fallback(request: VideoStreamRequest): String? =
        api.playbackFallback(request.detail, request.cid, request.quality)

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
                val detail = api.view(id)
                currentCoroutineContext().ensureActive()
                mutablePreviews.value = (mutablePreviews.value - id).toList().takeLast(2).toMap() + (id to detail)
                val page = detail.pages.firstOrNull { it.cid == cid } ?: detail.pages.firstOrNull { it.cid == detail.cid }
                val request = VideoStreamRequest(
                    detail, quality, page?.cid ?: detail.cid,
                    page?.duration?.takeIf { it > 0 } ?: detail.duration, codec, cdn,
                )
                val info = api.playInfo(detail, quality, request.cid, request.durationSec, codec, cdn)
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

    suspend fun warmMedia(
        info: PlayInfo,
        quality: Int,
        bvid: String,
        cid: Long,
        waitForBuffer: suspend () -> Unit,
    ) {
        val app = context ?: return
        if (bvid.isBlank() || cid <= 0L) return
        try {
            val selected = if (quality == 0) {
                automatic.select(info.qualities)
            } else {
                selectManualVideoQuality(info.qualities, quality)
            }
            val urls = resolvePlaybackSourceUrls(selected, info, false, false, supportsDolbyAudioDecoder()) ?: return
            waitForBuffer()
            val audioOnly = audioOnlyDefault()
            if (audioOnly && urls.audioUrl.isNullOrBlank()) return
            val mediaKey = "$bvid:$cid"
            val source = PlaybackSource(
                videoUrl = urls.videoUrl,
                audioUrl = urls.audioUrl,
                mediaKey = mediaKey,
                headers = mapOf("Referer" to "https://www.bilibili.com/video/$bvid/"),
                userAgent = BiliBackend.UA,
                autoPlay = false,
                dash = buildPlaybackPreloadDashSource(info, selected, audioOnly),
                audioOnly = audioOnly,
            )
            withContext(Dispatchers.Main.immediate) {
                HyperMediaPreloadManager.preload(app, mediaKey, source)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 预取失败时让前台按原有策略加载。
        }
    }
}
