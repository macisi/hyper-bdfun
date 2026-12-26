package com.aritxonly.bdfun.infra.playback

import android.content.Context
import com.aritxonly.bdfun.core.application.BackgroundQueueLoader
import com.aritxonly.bdfun.core.application.BackgroundTrack
import com.aritxonly.bdfun.core.application.EffectiveMediaQueue
import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.application.PlaybackSessionStateHolder
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.buildEffectiveMediaQueue
import com.aritxonly.bdfun.core.application.buildPlaybackDashSource
import com.aritxonly.bdfun.core.domain.PlaybackSettings
import com.aritxonly.bdfun.core.domain.videoPlaybackPages
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import java.util.concurrent.Executor

internal fun VideoDetail.toBackgroundVideoItem(
    cid: Long = this.cid,
    startPositionMs: Long = 0L,
): VideoItem = VideoItem(
    bvid = bvid, aid = aid, title = title, cover = cover, ownerName = ownerName,
    ownerFace = ownerFace, ownerMid = ownerMid, play = play, danmaku = danmaku,
    duration = duration, pubdate = pubdate,
    extras = VideoItemExtras(cid = cid, startPositionMs = startPositionMs),
)

internal fun teardownDetachedControllerAsync(
    executor: Executor,
    exo: PlaybackController?,
    scope: CoroutineScope?,
    t0: Long,
    trace: (String, String) -> Unit,
) {
    runCatching { exo?.pause() }
    trace("BGP", "stopDetached: pause returned in ${android.os.SystemClock.elapsedRealtime() - t0}ms")
    executor.execute {
        val t1 = android.os.SystemClock.elapsedRealtime()
        scope?.cancel()
        runCatching { exo?.pause() }
        trace("BGP", "teardown: stop done in ${android.os.SystemClock.elapsedRealtime() - t1}ms")
        runCatching { exo?.release() }
        trace("BGP", "teardown: release done in ${android.os.SystemClock.elapsedRealtime() - t1}ms")
        trace("BGP", "teardown: all done in ${android.os.SystemClock.elapsedRealtime() - t1}ms")
    }
}

/** 后台播放器队列投影、15 秒音频预取与播完决策辅助（控制 AndroidBackgroundPlayback 文件体量）。 */
internal fun buildDetachedQueueSnapshot(
    detail: VideoDetail?,
    currentCid: Long,
    queueState: PlaybackQueueState?,
    currentBvid: String?,
): EffectiveMediaQueue {
    val pages = detail?.let(::videoPlaybackPages).orEmpty()
    return buildEffectiveMediaQueue(
        pages = pages,
        currentCid = currentCid,
        queueState = queueState ?: PlaybackQueueState(),
        currentBvid = currentBvid ?: detail?.bvid.orEmpty(),
    )
}

internal fun detachedTrackSource(
    track: BackgroundTrack,
    qualityId: Int,
    userAgent: String,
    audioOnly: Boolean = true,
): PlaybackSource {
    val dash = if (audioOnly) track.playInfo?.let { buildPlaybackDashSource(it, qualityId, audioOnly = true) } else null
    val fallbackUrl = track.playInfo?.fallbackUrl ?: track.audioUrl
    return PlaybackSource(
        videoUrl = fallbackUrl,
        audioUrl = track.audioUrl,
        mediaKey = "${track.detail.bvid}:${track.cid}",
        headers = mapOf("Referer" to "https://www.bilibili.com/video/${track.detail.bvid}/"),
        userAgent = userAgent,
        dash = dash,
        audioOnly = audioOnly,
    )
}

internal suspend fun preloadNextDetachedAudioIfReady(
    context: Context?,
    playback: PlaybackSnapshot,
    detail: VideoDetail?,
    currentCid: Long,
    qualityId: Int,
    loopMode: Int,
    lastPreloadedFromKey: String?,
    queue: BackgroundQueueLoader,
    settings: PlaybackSettings,
    userAgent: String,
): String? {
    val ctx = context ?: return lastPreloadedFromKey
    val d = detail ?: return lastPreloadedFromKey
    val currentKey = "${d.bvid}:$currentCid"
    if (lastPreloadedFromKey == currentKey) return lastPreloadedFromKey
    if (!playback.playing || playback.durationMs <= 20_000L) return lastPreloadedFromKey
    val remaining = playback.durationMs - playback.positionMs
    if (remaining !in 1L..15_000L) return lastPreloadedFromKey
    val nextTrack = queue.preloadNextAudioTrack(
        detail = d,
        cid = currentCid,
        quality = qualityId,
        codec = settings.codecPreference,
        cdn = settings.cdnService,
        loopMode = loopMode,
    ) ?: return currentKey
    val source = detachedTrackSource(nextTrack, qualityId, userAgent, audioOnly = true)
    HyperMediaPreloadManager.preload(ctx, "${nextTrack.detail.bvid}:${nextTrack.cid}", source)
    return currentKey
}

internal enum class DetachedTrackEndAction {
    None,
    StoppedBySleepTimer,
    StoppedSingleTrack,
    RepeatSingle,
    SkipNext,
}

internal fun resolveDetachedTrackEndAction(
    session: PlaybackSessionStateHolder,
    exo: PlaybackController,
    detail: VideoDetail?,
    currentCid: Long,
    handedOff: HandedOffPlaybackState?,
    settings: PlaybackSettings,
): DetachedTrackEndAction {
    val pages = detail?.let(::videoPlaybackPages).orEmpty()
    val partCount = detail?.pages?.size ?: 0
    val index = pages.indexOfFirst { it.cid == currentCid }
    val hasNextPart = partCount > 1 && index >= 0 && index + 1 < partCount
    if (session.consumeTrackEndSleepStop(hasNextPart)) {
        return DetachedTrackEndAction.StoppedBySleepTimer
    }
    if (handedOff?.singleTrackPlay == true) {
        if (exo.refresh().playWhenReady) exo.pause()
        return DetachedTrackEndAction.StoppedSingleTrack
    }
    val loopMode = handedOff?.loopMode ?: settings.loopMode
    if (loopMode == 1) {
        exo.seekToAndPlay(0L)
        return DetachedTrackEndAction.RepeatSingle
    }
    return DetachedTrackEndAction.SkipNext
}
