package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.launch

/** 切换清晰度（复用已有有效 MPD，缺失时请求新地址并带 cid 过期守卫）。 */
fun VideoDetailSession.switchQuality(id: Int, currentProgressMs: Long) {
    detailHolder.continuation.cancel()
    val d = detailHolder.state.value.detail ?: return
    if (id == 0) {
        detailHolder.invalidateQualityRequest()
        selectionHolder.selectQuality(id, currentProgressMs)
        return
    }
    if (id == selectionHolder.state.value.quality) {
        detailHolder.invalidateQualityRequest()
        return
    }
    val cid = currentCid
    val read = detailHolder.state.value
    if (read.playInfoCid == cid && read.playInfo?.qualities?.any { it.id == id && it.videoUrl.isNotBlank() } == true) {
        detailHolder.invalidateQualityRequest()
        selectionHolder.selectQuality(id, currentProgressMs)
        return
    }
    val durationSec = d.pages.firstOrNull { it.cid == cid }?.duration?.takeIf { it > 0 } ?: d.duration
    val currentSettings = deps.settings()
    sessionScope.launch {
        when (detailHolder.requestQuality(
            VideoStreamRequest(d, id, cid, durationSec, currentSettings.codecPreference, currentSettings.cdnService),
        )) {
            QualitySwitchResult.Switched -> if (currentCid == cid) selectionHolder.selectQuality(id, currentProgressMs)
            QualitySwitchResult.Unavailable -> if (currentCid == cid) emitToast("该画质暂不可用，已保留当前画质")
            QualitySwitchResult.Stale -> Unit
        }
    }
}

/** 为过期播放地址续期，返回新地址与原子提交闭包。 */
suspend fun VideoDetailSession.refreshPlayInfo(): Pair<PlayInfo, () -> Unit>? {
    val d = detailHolder.state.value.detail ?: return null
    val cid = currentCid
    val durationSec = d.pages.firstOrNull { it.cid == cid }?.duration?.takeIf { it > 0 } ?: d.duration
    val currentSettings = deps.settings()
    return detailHolder.refreshPlayInfo(
        VideoStreamRequest(
            d,
            selectionHolder.state.value.quality,
            cid,
            durationSec,
            currentSettings.codecPreference,
            currentSettings.cdnService,
        ),
    )
}

/** 用户主动选集：先清掉尚未消费的续播许可，之后按进页自动播放设置起播。 */
fun VideoDetailSession.switchPage(page: VideoPage) {
    detailHolder.continuation.cancel()
    openPage(page)
}

/** 播完自动续播切页：只让目标分 P 的下一份播放源强制起播一次。 */
fun VideoDetailSession.continuePlaybackTo(page: VideoPage) {
    detailHolder.continuation.request(page.cid)
    openPage(page)
}

/** 切换分 P、UGC 合集单集或 PGC 剧集；失败时保持原曲目并标记可重试分集。 */
private fun VideoDetailSession.openPage(page: VideoPage) {
    val d = detailHolder.state.value.detail ?: run {
        detailHolder.continuation.cancel()
        return
    }
    if (page.cid == currentCid) {
        detailHolder.continuation.cancel()
        return
    }
    setFailedSwitchPage(null)
    val currentSettings = deps.settings()
    val qualityId = selectionHolder.state.value.quality
    val episode = d.episodes.firstOrNull { it.cid == page.cid }
    if (d.isPgc && episode != null && episode.epId > 0L) {
        sessionScope.launch {
            val switched = detailHolder.switchPgcEpisode(
                episode.epId,
                VideoStreamRequest(d, qualityId, page.cid, page.duration, currentSettings.codecPreference, currentSettings.cdnService),
                defaultQualityForNewVideo = deps.defaultVideoQuality,
            ) { loaded, quality ->
                selectionHolder.selectPage(loaded.cid.takeIf { it > 0L } ?: page.cid, loaded.bvid, quality)
                emitEffect(VideoDetailSessionEffect.ResetPlaybackProgress)
            }
            if (switched) setFailedSwitchPage(null) else {
                setFailedSwitchPage(page)
                emitToast("加载下一集失败，请重试")
            }
        }
        return
    }
    if (episode != null && episode.bvid.isNotBlank() && episode.bvid != d.bvid) {
        sessionScope.launch {
            val switched = detailHolder.switchEpisode(
                episode.bvid,
                VideoStreamRequest(d, qualityId, page.cid, page.duration, currentSettings.codecPreference, currentSettings.cdnService),
                defaultQualityForNewVideo = deps.defaultVideoQuality,
            ) { loaded, quality ->
                selectionHolder.selectPage(loaded.cid, loaded.bvid, quality)
                emitEffect(VideoDetailSessionEffect.ResetPlaybackProgress)
            }
            if (switched) {
                setFailedSwitchPage(null)
                val related = detailHolder.state.value.related
                if (related.isNotEmpty()) deps.readCache.putRelated(episode.bvid, related)
            } else {
                setFailedSwitchPage(page)
                emitToast("加载下一集失败，请重试")
            }
        }
        return
    }
    detailHolder.clearPageSource()
    selectionHolder.selectPage(page.cid)
    emitEffect(VideoDetailSessionEffect.ResetPlaybackProgress)
    sessionScope.launch {
        detailHolder.switchStream(
            VideoStreamRequest(d, qualityId, page.cid, page.duration, currentSettings.codecPreference, currentSettings.cdnService),
            reloadDanmaku = true,
        )
    }
}

/** 失败后原地重试当前视频与分 P 详情。 */
fun VideoDetailSession.reloadCurrentDetail() {
    val targetBvid = currentBvid.ifBlank { launchRequest.video.bvid }.takeIf { it.isNotBlank() } ?: return
    val targetCid = currentCid
    val currentSettings = deps.settings()
    setFailedSwitchPage(null)
    sessionScope.launch {
        detailHolder.load(
            bvid = targetBvid,
            quality = selectionHolder.state.value.quality,
            codec = currentSettings.codecPreference,
            cdn = currentSettings.cdnService,
            resume = { false },
            onPartSelected = { partCid -> selectionHolder.restoreCid(partCid, targetCid) },
            onReady = {},
            requestedCid = targetCid,
        )
    }
}

/** 播放下一分 P 或合集下一集。 */
fun VideoDetailSession.nextEpisode() {
    val d = detailHolder.state.value.detail ?: return
    val pageIndex = d.pages.indexOfFirst { it.cid == currentCid }
    val next = if (pageIndex >= 0 && pageIndex < d.pages.lastIndex) {
        d.pages[pageIndex + 1]
    } else {
        val episodeIndex = d.episodes.indexOfFirst { it.cid == currentCid || it.bvid == currentBvid }
        if (episodeIndex >= 0 && episodeIndex < d.episodes.lastIndex) {
            val ep = d.episodes[episodeIndex + 1]
            VideoPage(cid = ep.cid, page = episodeIndex + 2, part = ep.title, duration = ep.duration)
        } else null
    }
    if (next == null) emitToast("已经是最后一集") else switchPage(next)
}

/** 缓存当前分 P 的指定清晰度。 */
fun VideoDetailSession.cacheVideo(quality: Quality) {
    val d = detailHolder.state.value.detail ?: return
    val playInfo = detailHolder.state.value.playInfo
    val downloads = deps.downloads()
    if (downloads.findPlayable(currentBvid, currentCid) != null) {
        emitToast("已缓存")
        return
    }
    val audio = playInfo?.audioUrl
    if (audio.isNullOrBlank()) {
        emitToast("该清晰度暂时无法缓存")
        return
    }
    val seconds = playInfo.durationMs.div(1000L).toInt().takeIf { it > 0 } ?: d.duration
    val queued = downloads.enqueue(d, quality, currentCid, audio, seconds, playInfo.rawAudioUrl)
    emitToast(if (queued) "已加入缓存" else "该清晰度已在缓存中")
}

private data class SessionCacheTarget(
    val bvid: String,
    val cid: Long,
    val durationSec: Int,
    val epId: Long,
)

/** 选集批量加入离线缓存队列。 */
fun VideoDetailSession.cacheAll(quality: Quality) {
    val d = detailHolder.state.value.detail ?: return
    val targets = if (d.pages.size > 1) {
        d.pages.map { SessionCacheTarget(d.bvid, it.cid, it.duration, 0L) }
    } else {
        d.episodes.map { SessionCacheTarget(it.bvid, it.cid, it.duration, it.epId) }
    }
    if (targets.size <= 1) {
        cacheVideo(quality)
        return
    }
    emitToast("正在加入 ${targets.size} 集缓存…")
    val currentSettings = deps.settings()
    val downloads = deps.downloads()
    sessionScope.launch {
        var queued = 0
        var skipped = 0
        for (target in targets) {
            if (downloads.findPlayable(target.bvid, target.cid) != null) {
                skipped++
                continue
            }
            val resolved = detailHolder.resolveCacheSource(
                bvid = target.bvid,
                cid = target.cid,
                durationSec = target.durationSec,
                epId = target.epId,
                qualityId = quality.id,
                codecPreference = currentSettings.codecPreference,
                cdnService = currentSettings.cdnService,
            )
            if (resolved == null) {
                skipped++
                continue
            }
            val (episodeDetail, info) = resolved
            val cacheQuality = info.qualities.firstOrNull { it.id == quality.id }
            if (cacheQuality == null || info.audioUrl.isNullOrBlank()) {
                skipped++
                continue
            }
            val added = downloads.enqueue(
                detail = episodeDetail,
                quality = cacheQuality,
                cid = target.cid,
                audioUrl = info.audioUrl,
                durationSec = target.durationSec,
                rawAudioUrl = info.rawAudioUrl,
            )
            if (added) queued++ else skipped++
        }
        emitToast(if (skipped == 0) "已加入 $queued 集缓存" else "已加入 $queued 集，跳过 $skipped 集")
    }
}
