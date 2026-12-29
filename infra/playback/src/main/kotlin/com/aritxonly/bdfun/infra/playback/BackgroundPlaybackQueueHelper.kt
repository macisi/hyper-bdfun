package com.aritxonly.bdfun.infra.playback

import android.content.Context
import com.aritxonly.bdfun.core.application.BackgroundLoadContext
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
import com.aritxonly.bdfun.core.application.toListenQueueInput
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenModeInput
import com.aritxonly.bdfun.core.domain.ListenTrackDecision
import com.aritxonly.bdfun.core.domain.PlaybackSettings
import com.aritxonly.bdfun.core.domain.listenCurrentMediaFromDetail
import com.aritxonly.bdfun.core.domain.resolveListenNaturalEnd
import com.aritxonly.bdfun.core.domain.videoPlaybackPages
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executor

internal fun VideoDetail.toBackgroundVideoItem(
    cid: Long = this.cid,
    startPositionMs: Long = 0L,
): VideoItem = VideoItem(
    bvid = bvid, aid = aid, title = title, cover = cover, ownerName = ownerName,
    ownerFace = ownerFace, ownerMid = ownerMid, play = play, danmaku = danmaku,
    duration = duration, pubdate = pubdate,
    extras = VideoItemExtras(cid = cid, startPosition = com.aritxonly.bdfun.core.model.video.VideoStartPosition(startPositionMs)),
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

internal fun buildDetachedModeInput(
    handedOff: HandedOffPlaybackState?,
    settings: PlaybackSettings,
): ListenModeInput {
    val loopMode = handedOff?.loopMode ?: settings.loopMode
    val audioOnly = handedOff?.audioOnly ?: true
    val autoPlayNext = if (audioOnly) {
        settings.autoPlayNext || handedOff?.audioAutoPlayOverride == true
    } else {
        settings.autoPlayNext
    }
    val singleTrackPlay = audioOnly && (handedOff?.singleTrackPlay == true)
    return ListenModeInput(
        audioOnly = audioOnly,
        loopMode = loopMode,
        autoPlayNext = autoPlayNext,
        singleTrackPlay = singleTrackPlay,
    )
}

internal fun buildDetachedLoadContext(
    qualityId: Int,
    handedOff: HandedOffPlaybackState?,
    settings: PlaybackSettings,
    sessionSelection: ListenListSelection,
): BackgroundLoadContext {
    val mode = buildDetachedModeInput(handedOff, settings)
    val explicit = handedOff?.listenListSelection
        ?.takeUnless { it == ListenListSelection.Auto }
        ?: sessionSelection
    return BackgroundLoadContext(
        quality = qualityId,
        codec = settings.codecPreference,
        cdn = settings.cdnService,
        loopMode = mode.loopMode,
        audioOnly = mode.audioOnly,
        autoPlayNext = mode.autoPlayNext,
        singleTrackPlay = mode.singleTrackPlay,
        explicitSelection = explicit,
    )
}

/** 后台播放器队列投影、15 秒音频预取与播完决策辅助（控制 AndroidBackgroundPlayback 文件体量）。 */
internal fun buildDetachedQueueSnapshot(
    detail: VideoDetail?,
    currentCid: Long,
    queueState: PlaybackQueueState?,
    currentBvid: String?,
    handedOff: HandedOffPlaybackState? = null,
    settings: PlaybackSettings? = null,
    sessionSelection: ListenListSelection = ListenListSelection.Auto,
): EffectiveMediaQueue {
    val pages = detail?.let(::videoPlaybackPages).orEmpty()
    val bvid = currentBvid ?: detail?.bvid.orEmpty()
    if (settings == null) {
        return buildEffectiveMediaQueue(pages, currentCid, queueState ?: PlaybackQueueState(), bvid)
    }
    val mode = buildDetachedModeInput(handedOff, settings)
    val explicit = handedOff?.listenListSelection
        ?.takeUnless { it == ListenListSelection.Auto }
        ?: sessionSelection
    val media = listenCurrentMediaFromDetail(detail, bvid, currentCid)
    return buildEffectiveMediaQueue(mode, media, pages, queueState ?: PlaybackQueueState(), explicit)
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
    lastPreloadedFromKey: String?,
    queue: BackgroundQueueLoader,
    loadCtx: BackgroundLoadContext,
    userAgent: String,
): String? {
    val ctx = context ?: return lastPreloadedFromKey
    val d = detail ?: return lastPreloadedFromKey
    val currentKey = "${d.bvid}:$currentCid:${loadCtx.loopMode}:${loadCtx.explicitSelection}"
    if (lastPreloadedFromKey == currentKey) return lastPreloadedFromKey
    if (!playback.playing || playback.durationMs <= 20_000L) return lastPreloadedFromKey
    val remaining = playback.durationMs - playback.positionMs
    if (remaining !in 1L..15_000L) return lastPreloadedFromKey
    val nextTrack = queue.preloadNextAudioTrack(detail = d, cid = currentCid, ctx = loadCtx) ?: return currentKey
    val source = detachedTrackSource(nextTrack, loadCtx.quality, userAgent, audioOnly = true)
    HyperMediaPreloadManager.preload(ctx, "${nextTrack.detail.bvid}:${nextTrack.cid}", source)
    return currentKey
}

internal sealed interface DetachedEndDecision {
    data object None : DetachedEndDecision
    data object StoppedBySleepTimer : DetachedEndDecision
    data object StoppedSingleTrack : DetachedEndDecision
    data object RepeatSingle : DetachedEndDecision
    data class PlayDecision(val decision: ListenTrackDecision) : DetachedEndDecision
    data object ReloadCollection : DetachedEndDecision
    data object Stop : DetachedEndDecision
}

internal fun resolveDetachedTrackEndAction(
    session: PlaybackSessionStateHolder,
    exo: PlaybackController,
    detail: VideoDetail?,
    currentCid: Long,
    handedOff: HandedOffPlaybackState?,
    settings: PlaybackSettings,
    queueState: PlaybackQueueState?,
): DetachedEndDecision {
    val pages = detail?.let(::videoPlaybackPages).orEmpty()
    val partCount = detail?.pages?.size ?: 0
    val index = pages.indexOfFirst { it.cid == currentCid }
    val hasNextPart = partCount > 1 && index >= 0 && index + 1 < partCount
    if (session.consumeTrackEndSleepStop(hasNextPart)) {
        return DetachedEndDecision.StoppedBySleepTimer
    }
    val mode = buildDetachedModeInput(handedOff, settings)
    if (mode.singleTrackPlay) {
        if (exo.refresh().playWhenReady) exo.pause()
        return DetachedEndDecision.StoppedSingleTrack
    }
    if (mode.loopMode == 1) {
        exo.seekToAndPlay(0L)
        return DetachedEndDecision.RepeatSingle
    }
    val d = detail ?: return DetachedEndDecision.Stop
    val media = listenCurrentMediaFromDetail(d, d.bvid, currentCid)
    val explicit = handedOff?.listenListSelection
        ?.takeUnless { it == ListenListSelection.Auto }
        ?: session.state.value.listenListSelection
    return when (val decision = resolveListenNaturalEnd(mode, media, (queueState ?: PlaybackQueueState()).toListenQueueInput(), explicit)) {
        ListenTrackDecision.RepeatSingle -> {
            exo.seekToAndPlay(0L)
            DetachedEndDecision.RepeatSingle
        }
        is ListenTrackDecision.PlayPart,
        is ListenTrackDecision.PlayEpisode,
        is ListenTrackDecision.PlayQueueItem -> DetachedEndDecision.PlayDecision(decision)
        ListenTrackDecision.ReloadCollection -> DetachedEndDecision.ReloadCollection
        else -> DetachedEndDecision.Stop
    }
}

/**
 * 后台播放监测：
 * 1) 播完边沿通过 `distinctUntilChanged` 触发，避免 `StateFlow` 在 `ended=true` 时立即返回造成主线程死循环；
 * 2) 仅在 `playing=true` 时每 1s 刷新进度与检查 15s 预加载，暂停/播完后自然挂起，零轮询。
 */
internal fun launchDetachedMonitoring(
    exo: PlaybackController,
    scope: CoroutineScope,
    isCurrent: () -> Boolean,
    endKeyProvider: () -> String,
    isSkipActive: () -> Boolean,
    readHandledEndKey: () -> String?,
    writeHandledEndKey: (String?) -> Unit,
    onTrackEnd: () -> Unit,
    onPlayingTick: suspend (PlaybackSnapshot) -> Unit,
) {
    scope.launch {
        exo.state
            .map { it.playing to it.ended }
            .distinctUntilChanged()
            .collect { (_, ended) ->
                if (!isCurrent()) return@collect
                val endKey = endKeyProvider()
                if (ended && readHandledEndKey() != endKey && !isSkipActive()) {
                    writeHandledEndKey(endKey)
                    onTrackEnd()
                } else if (!ended && readHandledEndKey() == endKey) {
                    writeHandledEndKey(null)
                }
            }
    }
    scope.launch {
        exo.state
            .map { it.playing }
            .distinctUntilChanged()
            .collectLatest { isPlaying ->
                if (!isPlaying) return@collectLatest
                while (currentCoroutineContext().isActive && isCurrent()) {
                    val playback = exo.refresh()
                    onPlayingTick(playback)
                    if (!playback.playing) break
                    delay(1_000L)
                }
            }
    }
}
