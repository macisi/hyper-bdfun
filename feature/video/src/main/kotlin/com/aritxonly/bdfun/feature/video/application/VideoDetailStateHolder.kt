package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VideoDetailReadState(
    val detail: VideoDetail? = null,
    val related: List<VideoItem> = emptyList(),
    val playInfo: PlayInfo? = null,
    val danmaku: List<DanmakuItem> = emptyList(),
    /**
     * [danmaku] 归属的 cid。
     *
     * 切集时 cid 会先于弹幕请求生效，若界面只看到「新 page.cid + 旧 danmaku」就直接登记，
     * 旧列表会被写进新 cid 的分段缓存，之后再也不会被覆盖。带上归属后渲染层才能拒收。
     */
    val danmakuCid: Long = 0L,
    val loading: Boolean = true,
    val error: AppError? = null,
    val playError: AppError? = null,
    val localItems: List<VideoItem> = emptyList(),
    val localTitle: String = "",
    val playInfoCid: Long = 0L,
)

enum class QualitySwitchResult { Switched, Unavailable, Stale }

/** 缓存与离线数据由入口提供；首屏播放就绪后，推荐和弹幕继续并行补齐。 */
internal class VideoDetailStateHolder(
    private val repository: VideoRepository,
    initialRelated: List<VideoItem> = emptyList(),
    private val playback: VideoPlaybackRepository,
) {
    private val mutableState = MutableStateFlow(VideoDetailReadState(related = initialRelated.toList()))
    val state = mutableState.asStateFlow()
    /** 播完自动续播的一次性起播许可；取源失败或用户主动选集时在这里取消。 */
    val continuation = PlaybackContinuationStateHolder()
    private var revision = 0L
    private var streamRevision = 0L
    private var qualityRevision = 0L
    private var danmakuRevision = 0L
    /** 本地列表独立保存，避免覆盖接口返回的原合集。 */
    fun setLocalCollection(items: List<VideoItem>, title: String) {
        mutableState.update { it.copy(localItems = items.toList(), localTitle = title) }
    }

    private fun publish(transform: (VideoDetailReadState) -> VideoDetailReadState) {
        mutableState.update(transform)
    }

    fun restoreDetail(detail: VideoDetail) {
        publish { it.copy(detail = detail) }
    }

    fun restoreRelated(related: List<VideoItem>) {
        publish { it.copy(related = related.toList()) }
    }

    fun restore(
        detail: VideoDetail, playInfo: PlayInfo?, danmaku: List<DanmakuItem>, related: List<VideoItem>,
        danmakuCid: Long = detail.cid,
        playInfoCid: Long = danmakuCid,
    ) {
        revision++
        streamRevision++
        qualityRevision++
        danmakuRevision++
        publish {
            it.copy(detail = detail, related = related.toList(), playInfo = playInfo, playInfoCid = playInfoCid,
                danmaku = danmaku.toList(), danmakuCid = danmakuCid, loading = false)
        }
    }

    fun invalidateQualityRequest() {
        qualityRevision++
    }

    fun appendDanmaku(item: DanmakuItem) {
        publish { it.copy(danmaku = it.danmaku + item) }
    }

    suspend fun fetchDetail(bvid: String): Outcome<VideoDetail> = repository.videoDetail(bvid)

    suspend fun fetchRelated(bvid: String): List<VideoItem> = when (val result = repository.related(bvid)) {
        is Outcome.Success -> result.value
        is Outcome.Failure -> emptyList()
    }

    suspend fun resumePosition(detail: VideoDetail): Long {
        val raw = playback.resumePosition(detail).valueOr(0L)
        return normalizeResumePositionMs(raw, detail.duration.toLong() * 1000L)
    }

    /**
     * 选集缓存用：解析某一集的详情和指定清晰度的播放信息。
     *
     * 多 P 视频直接复用当前详情（同一个 bvid 的不同 cid）；PGC 用 ep_id 重新取详情；
     * UGC 合集的其它单集按 bvid 取详情。失败（无版权/无音轨等）返回 null 由上层跳过。
     */
    suspend fun resolveCacheSource(
        bvid: String, cid: Long, durationSec: Int, epId: Long, qualityId: Int,
        codecPreference: String, cdnService: String,
    ): Pair<VideoDetail, PlayInfo>? {
        val current = mutableState.value.detail
        val detail = when {
            epId > 0L -> (repository.pgcEpisode(epId) as? Outcome.Success)?.value
            current != null && bvid == current.bvid -> current
            bvid.isNotBlank() -> (repository.videoDetail(bvid) as? Outcome.Success)?.value
            else -> current
        } ?: return null
        val request = VideoStreamRequest(
            detail = detail,
            quality = qualityId,
            cid = if (cid > 0L) cid else detail.cid,
            durationSec = durationSec.takeIf { it > 0 } ?: detail.duration,
            codecPreference = codecPreference,
            cdnService = cdnService,
        )
        val info = (playback.playInfo(request) as? Outcome.Success)?.value ?: return null
        return detail to info
    }

    suspend fun load(
        bvid: String,
        quality: Int,
        codec: String,
        cdn: String,
        resume: () -> Boolean,
        onPartSelected: (Long) -> Unit,
        onReady: (Long) -> Unit,
        requestedCid: Long = 0L,
        epId: Long = 0L,
        seasonId: Long = 0L,
    ) = coroutineScope {
        val request = ++revision
        val stream = ++streamRevision
        val commentsVersion = ++danmakuRevision
        publish { it.copy(loading = true, error = null, playError = null) }
        try {
            // PGC 只能按 ep_id/season_id 取详情：既要 64 位新 aid，也要拿整季剧集供合集列表使用。
            val result = if (epId > 0L || seasonId > 0L) repository.pgcEpisode(epId, seasonId)
            else repository.videoDetail(bvid)
            if (request != revision) return@coroutineScope false
            if (result is Outcome.Failure) {
                publish { it.copy(error = result.error) }
                return@coroutineScope false
            }
            val detail = (result as Outcome.Success).value
            restoreDetail(detail)
            val part = detail.forPlaybackPart(requestedCid)
            onPartSelected(part.cid)
            val shouldResume = resume()
            val play = async { playback.playInfo(VideoStreamRequest(part, quality, codecPreference = codec, cdnService = cdn)) }
            val danmaku = async { playback.danmaku(part.cid, part.duration).valueOr(emptyList()) }
            val related = async { if (detail.bvid.isBlank()) emptyList() else fetchRelated(detail.bvid) }
            val progress = async { if (shouldResume) resumePosition(part) else 0L }
            val source = play.await()
            val position = progress.await()
            if (request != revision) return@coroutineScope false
            publish { current ->
                if (stream == streamRevision) current.copy(
                    playInfo = source.valueOr(null), playInfoCid = part.cid, loading = false,
                    playError = (source as? Outcome.Failure)?.error,
                ) else current.copy(loading = false)
            }
            if (commentsVersion == danmakuRevision) onReady(position)
            val comments = danmaku.await()
            val recommendations = related.await()
            if (request != revision) return@coroutineScope false
            publish { it.copy(
                danmaku = if (commentsVersion == danmakuRevision) comments else it.danmaku,
                danmakuCid = if (commentsVersion == danmakuRevision) part.cid else it.danmakuCid,
                related = recommendations.ifEmpty { it.related },
            ) }
            true
        } finally {
            if (request == revision) publish { it.copy(loading = false) }
        }
    }

    /** 切换分 P 时先丢弃上一集的播放源，避免新 cid 在地址回来前绑定旧地址。 */
    fun clearPageSource() {
        streamRevision++
        publish { it.copy(playInfo = null, playInfoCid = 0L, playError = null) }
    }

    /** 清晰度只换播放源；分 P 保持原先先换源、再加载弹幕的顺序。 */
    suspend fun switchStream(request: VideoStreamRequest, reloadDanmaku: Boolean): Boolean {
        val version = ++streamRevision
        qualityRevision++
        val commentsVersion = if (reloadDanmaku) ++danmakuRevision else danmakuRevision
        val source = playback.playInfo(request)
        if (version != streamRevision) return false
        if (source is Outcome.Failure) continuation.cancel(request.cid)
        publish {
            it.copy(playInfo = source.valueOr(null), playInfoCid = request.cid,
                playError = (source as? Outcome.Failure)?.error)
        }
        if (reloadDanmaku) {
            val comments = playback.danmaku(request.cid, request.durationSec).valueOr(emptyList())
            // 归属戳与弹幕一起发布；换清晰度（reloadDanmaku=false）不经过这里，旧归属保持不变。
            if (commentsVersion == danmakuRevision) publish { it.copy(danmaku = comments, danmakuCid = request.cid) }
        }
        return version == streamRevision
    }

    /** 手动切画质先确认新地址确实包含目标档且有视频轨，不可用或静默降级时保留当前流。 */
    suspend fun requestQuality(request: VideoStreamRequest): QualitySwitchResult {
        val qualityVersion = ++qualityRevision
        val version = streamRevision
        val current = state.value
        if (current.playInfoCid == request.cid &&
            current.playInfo?.qualities?.any { it.id == request.quality && it.videoUrl.isNotBlank() } == true) {
            return QualitySwitchResult.Switched
        }
        val source = playback.playInfo(request)
        if (version != streamRevision || qualityVersion != qualityRevision) return QualitySwitchResult.Stale
        val info = (source as? Outcome.Success)?.value
        if (info == null || info.qualities.none { it.id == request.quality && it.videoUrl.isNotBlank() }) {
            return QualitySwitchResult.Unavailable
        }
        publish { it.copy(playInfo = info, playInfoCid = request.cid, playError = null) }
        return QualitySwitchResult.Switched
    }

    /** 过期播放地址续期用：先拉新地址，等播放器无缝切源成功后再提交状态，避免 Compose 提前重建。 */
    suspend fun refreshPlayInfo(request: VideoStreamRequest): Pair<PlayInfo, () -> Unit>? {
        val version = streamRevision
        val outcome = playback.playInfo(request)
        if (version != streamRevision || outcome !is Outcome.Success) return null
        val fresh = outcome.value
        return fresh to {
            if (version == streamRevision) {
                publish { it.copy(playInfo = fresh, playInfoCid = request.cid, playError = null) }
            }
        }
    }

    suspend fun switchEpisode(
        bvid: String,
        request: VideoStreamRequest,
        defaultQualityForNewVideo: () -> Int,
        onDetail: (VideoDetail, Int) -> Unit,
    ): Boolean {
        val selection = ++revision
        val streamStart = streamRevision
        val result = repository.videoDetail(bvid)
        if (selection != revision || streamStart != streamRevision) return false
        if (result !is Outcome.Success) {
            continuation.cancel(request.cid)
            return false
        }
        val targetPart = result.value.forPlaybackPart(request.cid)
        val quality = resolveVideoQualityForTarget(
            request.detail.bvid, targetPart.bvid, request.quality, defaultQualityForNewVideo,
        )
        val streamReq = request.copy(detail = targetPart, cid = targetPart.cid, durationSec = targetPart.duration, quality = quality)
        return commitSwitchedEpisode(selection, streamStart, targetPart, streamReq, targetPart.bvid, onDetail)
    }

    /** 番剧/影视换集：先确认详情与播放流都成功再原子提交，避免失败后破坏当前曲目。 */
    suspend fun switchPgcEpisode(
        epId: Long,
        request: VideoStreamRequest,
        defaultQualityForNewVideo: () -> Int,
        onDetail: (VideoDetail, Int) -> Unit,
    ): Boolean {
        val selection = ++revision
        val streamStart = streamRevision
        val result = repository.pgcEpisode(epId)
        if (selection != revision || streamStart != streamRevision) return false
        if (result !is Outcome.Success) {
            continuation.cancel(request.cid)
            return false
        }
        val detail = result.value
        val quality = resolveVideoQualityForTarget(
            request.detail.bvid, detail.bvid, request.quality, defaultQualityForNewVideo,
        )
        val cid = detail.cid.takeIf { it > 0L } ?: request.cid
        val streamReq = request.copy(detail = detail, cid = cid, quality = quality)
        return commitSwitchedEpisode(selection, streamStart, detail, streamReq, detail.bvid, onDetail)
    }

    private suspend fun commitSwitchedEpisode(
        selection: Long,
        streamStart: Long,
        detail: VideoDetail,
        streamReq: VideoStreamRequest,
        relatedBvid: String,
        onDetail: (VideoDetail, Int) -> Unit,
    ): Boolean {
        val streamOutcome = playback.playInfo(streamReq)
        if (selection != revision || streamStart != streamRevision) return false
        if (streamOutcome !is Outcome.Success) {
            continuation.cancel(streamReq.cid)
            return false
        }
        val stream = ++streamRevision
        val commentsVersion = ++danmakuRevision
        publish { it.copy(detail = detail, playInfo = streamOutcome.value, playInfoCid = streamReq.cid, playError = null) }
        onDetail(detail, streamReq.quality)
        val comments = playback.danmaku(streamReq.cid, streamReq.durationSec).valueOr(emptyList())
        if (commentsVersion == danmakuRevision) publish { it.copy(danmaku = comments, danmakuCid = streamReq.cid) }
        val related = if (relatedBvid.isBlank()) emptyList() else fetchRelated(relatedBvid)
        if (selection == revision && stream == streamRevision) restoreRelated(related)
        return true
    }

    private fun <T> Outcome<T>.valueOr(fallback: T): T = when (this) {
        is Outcome.Success -> value
        is Outcome.Failure -> fallback
    }
}

/** 只使用当前稿件里的分 P；详情本身仍保留接口给出的默认 CID。 */
internal fun VideoDetail.forPlaybackPart(requestedCid: Long): VideoDetail {
    val page = requestedCid.takeIf { it > 0L }?.let { wanted -> pages.firstOrNull { it.cid == wanted } }
        ?: pages.firstOrNull { it.cid == cid }
        ?: return this
    return copy(info = info.copy(cid = page.cid, duration = page.duration.takeIf { it > 0 } ?: duration))
}
