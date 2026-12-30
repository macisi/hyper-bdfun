package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.domain.pickPreferredRewindSubtitleTrack
import com.aritxonly.bdfun.core.model.video.VideoItem

/** 视频详情初始加载瀑布流与缓存回填：竖屏预载 -> 离线缓存 -> 内存缓存 -> 网络加载。 */
internal suspend fun VideoDetailSession.runInitialWaterfall(portraitActive: Boolean) {
    val video = launchRequest.video
    if (preparedFromPortrait) {
        restorePortraitPrepared(video)
        return
    }
    mutableMetaReady.value = false
    if (tryRestoreOffline(video)) return
    if (tryRestoreMemoryCache(video)) return
    loadFromNetwork(video, portraitActive)
}

private suspend fun VideoDetailSession.restorePortraitPrepared(video: VideoItem) {
    loading?.join()
    if (preparedCid > 0L) selectionHolder.restoreCid(preparedCid, video.cid)
    val meta = metadataHolder.state.value
    if (deps.settings().subtitlesEnabled && meta.selectedSubtitle == null && meta.subtitles.isNotEmpty()) {
        pickPreferredRewindSubtitleTrack(meta.subtitles)?.let { metadataHolder.selectSubtitle(it) }
    }
    cacheLoadedVideo()
    deps.log("VIDEO", "source=portrait-prepared bvid=${video.bvid}")
}

private fun VideoDetailSession.tryRestoreOffline(video: VideoItem): Boolean {
    val downloads = deps.downloads()
    val offline = downloads.findPlayable(video.bvid, video.cid) ?: return false
    val offlinePlay = downloads.playInfo(offline)
    deps.log(
        "VIDEO",
        "source=offline bvid=${video.bvid} qualities=${offlinePlay.qualities.size} audio=${offlinePlay.audioUrl != null}",
    )
    detailHolder.restore(
        downloads.detail(offline),
        offlinePlay,
        emptyList(),
        emptyList(),
        danmakuCid = offline.cid,
    )
    selectionHolder.restoreCid(offline.cid, video.cid)
    return true
}

private suspend fun VideoDetailSession.tryRestoreMemoryCache(video: VideoItem): Boolean {
    val cached = deps.readCache.video(video.bvid)?.takeIf { it.matchesPart(video.cid) } ?: return false
    deps.log(
        "VIDEO",
        "source=memory-cache bvid=${video.bvid} qualities=${cached.playInfo?.qualities?.size} " +
            "audio=${cached.playInfo?.audioUrl != null}",
    )
    detailHolder.restore(
        cached.detail,
        cached.playInfo,
        cached.danmaku,
        cached.related.ifEmpty { deps.readCache.related(video.bvid).orEmpty() },
        danmakuCid = cached.playbackCid,
    )
    val part = cached.detail.forPlaybackPart(video.cid)
    selectionHolder.restoreCid(part.cid, video.cid)
    if (deps.settings().resumePlayback && selectionHolder.state.value.resumePositionMs <= 0L) {
        selectionHolder.offerCloudResume(detailHolder.resumePosition(part))
    }
    return true
}

private suspend fun VideoDetailSession.loadFromNetwork(video: VideoItem, portraitActive: Boolean) {
    val currentSettings = deps.settings()
    val loadedSuccessfully = detailHolder.load(
        video.bvid,
        launchRequest.defaultQuality,
        currentSettings.codecPreference,
        currentSettings.cdnService,
        resume = {
            !portraitActive && currentSettings.resumePlayback && selectionHolder.state.value.resumePositionMs <= 0L
        },
        onPartSelected = { partCid ->
            selectionHolder.restoreCid(
                partCid,
                video.cid,
                detailHolder.state.value.detail?.bvid.orEmpty(),
            )
        },
        requestedCid = video.cid,
        onReady = { position ->
            selectionHolder.offerCloudResume(position)
            val ready = detailHolder.state.value
            deps.log(
                "VIDEO",
                "source=network bvid=${video.bvid} epId=${launchRequest.epId} hasInfo=${ready.playInfo != null} " +
                    "qualities=${ready.playInfo?.qualities?.size} audio=${ready.playInfo?.audioUrl != null} " +
                    "err=${ready.playError}",
            )
        },
        epId = launchRequest.epId,
        seasonId = launchRequest.seasonId,
    )
    if (loadedSuccessfully) cacheLoadedVideo()
}

internal fun VideoDetailSession.cacheLoadedVideo() {
    val loaded = detailHolder.state.value
    val d = loaded.detail ?: return
    if (loaded.related.isNotEmpty() && d.bvid.isNotBlank()) deps.readCache.putRelated(d.bvid, loaded.related)
    val part = d.forPlaybackPart(launchRequest.video.cid)
    val selected = selectionHolder.state.value
    if (d.bvid.isNotBlank() && selected.bvid == d.bvid && selected.cid == part.cid) {
        val interaction = interactionHolder.state.value
        val merged = if (interaction.detail?.bvid == d.bvid) {
            d.copy(
                interaction = d.interaction.copy(
                    liked = interaction.liked,
                    coined = interaction.coined,
                    favorited = interaction.favorited,
                ),
                counts = d.counts.copy(
                    like = interaction.likeCount,
                    coin = interaction.coinCount,
                    favorite = interaction.favoriteCount,
                ),
            )
        } else d
        deps.readCache.putVideo(d.bvid, VideoCacheEntry(merged, loaded.playInfo, loaded.danmaku, loaded.related, part.cid))
    }
}
