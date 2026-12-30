package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.ListenCurrentMedia
import com.aritxonly.bdfun.core.domain.ListenEffectiveScope
import com.aritxonly.bdfun.core.domain.ListenModeInput
import com.aritxonly.bdfun.core.domain.ListenPlayMode
import com.aritxonly.bdfun.core.domain.ListenTrackDecision
import com.aritxonly.bdfun.core.domain.ListenTrackKey
import com.aritxonly.bdfun.core.domain.PlaybackSettings
import com.aritxonly.bdfun.core.domain.VideoPlaybackRepository
import com.aritxonly.bdfun.core.domain.VideoRepository
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.domain.defaultVideoQuality
import com.aritxonly.bdfun.core.domain.nextListenPlayMode
import com.aritxonly.bdfun.core.domain.resolveInitialVideoAudioOnly
import com.aritxonly.bdfun.core.domain.resolveListenNaturalEnd
import com.aritxonly.bdfun.core.domain.resolveListenPlayMode
import com.aritxonly.bdfun.core.domain.shouldStopAfterPlaybackEnded
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.bdfun.core.model.video.VideoStartPosition

const val COLLECTION_LOAD_FAILED_TOAST = "合集信息加载失败，点击重试后再继续连播"

data class ListenStreamPreferences(
    val wifiQuality: Int = 0,
    val cellularQuality: Int = 0,
    val isCellular: Boolean = false,
    val codec: String = "auto",
    val cdn: String = "",
    val autoPlayNext: Boolean = true,
    val loopMode: Int = 0,
    val defaultSpeed: Float = 1f,
    val defaultAudioOnlyMode: Int = 0,
    val userAgent: String = "",
) {
    fun defaultQuality(): Int = defaultVideoQuality(isCellular, wifiQuality, cellularQuality)
    fun initialAudioOnly(): Boolean = resolveInitialVideoAudioOnly(defaultAudioOnlyMode, isCellular)
}

fun PlaybackSettings.toListenStreamPreferences(
    isCellular: Boolean = false,
    userAgent: String = "",
): ListenStreamPreferences = ListenStreamPreferences(
    wifiQuality = wifiQualityPreference,
    cellularQuality = cellularQualityPreference,
    isCellular = isCellular,
    codec = codecPreference,
    cdn = cdnService,
    autoPlayNext = autoPlayNext,
    loopMode = loopMode,
    defaultSpeed = defaultPlaybackSpeed,
    defaultAudioOnlyMode = defaultAudioOnlyMode,
    userAgent = userAgent,
)

fun interface AudioPreloadSink {
    fun preload(mediaKey: String, source: PlaybackSource)
}

/**
 * 进程内原地保活的听视频/播放模式状态：
 * 经历 Background Hand-Off 与从 Floating Disc 回收时无需经由 HandedOffPlaybackState 来回拷贝，
 * 且是生成 [ListenModeInput] 的全仓唯一真相。
 */
data class ListenSessionModeState(
    val bvid: String = "",
    val cid: Long = 0L,
    val audioOnly: Boolean = false,
    val loopMode: Int = 0,
    val autoPlayNext: Boolean = true,
    val audioSingleTrackPlay: Boolean = false,
    val audioAutoPlayOverride: Boolean = false,
    val speed: Float = 1f,
) {
    fun toModeInput(): ListenModeInput = ListenModeInput(
        audioOnly = audioOnly,
        loopMode = loopMode.coerceIn(0, 2),
        autoPlayNext = if (audioOnly) autoPlayNext || audioAutoPlayOverride else autoPlayNext,
        singleTrackPlay = audioOnly && audioSingleTrackPlay,
    )

    fun currentListenPlayMode(): ListenPlayMode = resolveListenPlayMode(
        loopMode = loopMode.coerceIn(0, 2),
        autoPlayNext = autoPlayNext || audioAutoPlayOverride,
        singleTrackPlay = audioSingleTrackPlay,
    )

    fun cycledListenPlayMode(): Pair<ListenSessionModeState, ListenPlayMode> {
        val next = nextListenPlayMode(currentListenPlayMode())
        val updated = when (next) {
            ListenPlayMode.SinglePlay -> copy(
                audioSingleTrackPlay = true,
                audioAutoPlayOverride = false,
            )
            ListenPlayMode.Sequential -> copy(
                audioSingleTrackPlay = false,
                loopMode = 0,
                audioAutoPlayOverride = true,
            )
            ListenPlayMode.SingleLoop -> copy(
                audioSingleTrackPlay = false,
                loopMode = 1,
                audioAutoPlayOverride = false,
            )
            ListenPlayMode.ListLoop -> copy(
                audioSingleTrackPlay = false,
                loopMode = 2,
                audioAutoPlayOverride = true,
            )
        }
        return updated to next
    }
}

data class ListenForegroundDefaults(
    val speed: Float = 1f,
    val autoPlayNext: Boolean = true,
    val loopMode: Int = 0,
    val initialAudioOnly: Boolean = false,
)

data class ListenAutoNextTarget(
    val item: VideoItem,
    val trackKey: ListenTrackKey = ListenTrackKey(item.bvid, item.cid),
    val targetIndex: Int = -1,
)

interface ForegroundTrackNavigator {
    fun selectPage(page: VideoPage)
    fun openVideo(item: VideoItem): Boolean
    fun requestAutoNextTarget(target: ListenAutoNextTarget) {
        openVideo(target.item)
    }
    fun reloadDetail() {}
}

sealed interface ListenEndOutcome {
    data object NotEnded : ListenEndOutcome
    data object AlreadyHandled : ListenEndOutcome
    data object StoppedBySleepTimer : ListenEndOutcome
    data object RepeatedSingle : ListenEndOutcome
    data class PlayTarget(val decision: ListenTrackDecision) : ListenEndOutcome
    data object ReloadCollection : ListenEndOutcome
    data class Waiting(val decision: ListenTrackDecision) : ListenEndOutcome
    data object StoppedWithCollectionRetry : ListenEndOutcome
    data object Stopped : ListenEndOutcome
}

fun normalizeListenQueueVideo(item: VideoItem, audioOnly: Boolean): VideoItem =
    if (!audioOnly) item else item.copy(extras = item.extras.copy(startPosition = VideoStartPosition()))

fun VideoEpisode.toListenSwitchPage(index: Int = 0): VideoPage = VideoPage(
    cid = cid,
    page = index + 1,
    part = title,
    duration = duration,
)

fun VideoDetail.toBackgroundVideoItem(
    cid: Long = this.cid,
    startPositionMs: Long = 0L,
): VideoItem = VideoItem(
    bvid = bvid, aid = aid, title = title, cover = cover, ownerName = ownerName,
    ownerFace = ownerFace, ownerMid = ownerMid, play = play, danmaku = danmaku,
    duration = duration, pubdate = pubdate,
    extras = VideoItemExtras(cid = cid, startPosition = VideoStartPosition(startPositionMs)),
)

fun buildPureAudioPlaybackSource(
    track: BackgroundTrack,
    fallbackQualityId: Int,
    userAgent: String,
    speed: Float = 1f,
): PlaybackSource {
    val effectiveQuality = track.requestedQuality ?: fallbackQualityId
    val dash = track.playInfo?.let { buildPlaybackDashSource(it, effectiveQuality, audioOnly = true) }
    val fallbackUrl = track.playInfo?.fallbackUrl ?: track.audioUrl
    return PlaybackSource(
        videoUrl = fallbackUrl,
        audioUrl = track.audioUrl,
        mediaKey = "${track.detail.bvid}:${track.cid}",
        headers = mapOf("Referer" to "https://www.bilibili.com/video/${track.detail.bvid}/"),
        userAgent = userAgent,
        speed = speed,
        dash = dash,
        audioOnly = true,
    )
}

/** 统一按当前投影范围与稳定曲目标识把队列下标解析为 [ListenTrackDecision]。 */
fun resolveQueueIndexDecision(
    index: Int,
    projected: EffectiveMediaQueue,
    media: ListenCurrentMedia,
    pages: List<VideoPage>,
    queueState: PlaybackQueueState,
    expectedTrackKey: ListenTrackKey? = projected.targetKeys.getOrNull(index),
): ListenTrackDecision = when (projected.scope) {
    ListenEffectiveScope.NativeCollection -> {
        val episode = if (expectedTrackKey != null && expectedTrackKey.bvid.isNotBlank()) {
            media.episodes.firstOrNull { expectedTrackKey.matches(it.bvid, it.cid) }
        } else {
            media.episodes.getOrNull(index)
        }
        if (episode != null) ListenTrackDecision.PlayEpisode(episode) else ListenTrackDecision.Stop
    }
    ListenEffectiveScope.SourceQueue -> {
        val resolved = if (expectedTrackKey != null && expectedTrackKey.bvid.isNotBlank()) {
            val matched = queueState.items.indexOfFirst { expectedTrackKey.matches(it.bvid, it.cid) }
            if (matched >= 0) matched to queueState.items[matched] else null
        } else {
            queueState.items.getOrNull(index)?.let { index to it }
        }
        if (resolved != null) {
            val (targetIdx, item) = resolved
            val cid = expectedTrackKey?.cid?.takeIf { it > 0L } ?: item.cid
            ListenTrackDecision.PlayQueueItem(item, targetIdx, ListenTrackKey(item.bvid, cid))
        } else {
            ListenTrackDecision.Stop
        }
    }
    ListenEffectiveScope.CurrentVideoOnly -> {
        val page = if (expectedTrackKey != null && expectedTrackKey.cid > 0L) {
            pages.firstOrNull { it.cid == expectedTrackKey.cid }
        } else {
            pages.getOrNull(index)
        }
        if (page != null) ListenTrackDecision.PlayPart(page) else ListenTrackDecision.Stop
    }
}

internal class ListenTrackEndTracker {
    var dispatchedEndKey: String? = null
    var stoppedBySleepKey: String? = null
    private var reloadedCollectionKey: String? = null
    private var notifiedRetryKey: String? = null

    fun willContinue(
        ended: Boolean,
        media: ListenCurrentMedia,
        mode: ListenModeInput,
        session: PlaybackSessionStateHolder,
        queue: PlaybackQueueStateHolder,
    ): Boolean {
        if (!ended) return false
        val mediaKey = "${media.bvid}:${media.cid}"
        if (stoppedBySleepKey == mediaKey) return false
        val partIdx = media.parts.indexOfFirst { it.cid == media.cid }
        val hasNextPart = media.parts.size > 1 && partIdx >= 0 && partIdx + 1 < media.parts.size
        if (shouldStopAfterPlaybackEnded(session.state.value.sleepTimer, hasNextPart)) return false
        if (dispatchedEndKey == mediaKey) return true
        val decision = resolveListenNaturalEnd(mode, media, queue.state.value.toListenQueueInput(), session.state.value.listenListSelection)
        return decision != ListenTrackDecision.Stop && decision != ListenTrackDecision.StopWithCollectionRetry
    }

    fun evaluateAndApply(
        controller: PlaybackController,
        media: ListenCurrentMedia,
        mode: ListenModeInput,
        session: PlaybackSessionStateHolder,
        queue: PlaybackQueueStateHolder,
        toast: (String) -> Unit,
    ): ListenEndOutcome {
        val mediaKey = "${media.bvid}:${media.cid}"
        if (!controller.state.value.ended) {
            clearIfMatching(mediaKey)
            return ListenEndOutcome.NotEnded
        }
        if (dispatchedEndKey == mediaKey || stoppedBySleepKey == mediaKey) return ListenEndOutcome.AlreadyHandled
        val partIdx = media.parts.indexOfFirst { it.cid == media.cid }
        val hasNextPart = media.parts.size > 1 && partIdx >= 0 && partIdx + 1 < media.parts.size
        if (session.consumeTrackEndSleepStop(hasNextPart)) {
            if (session.controller !== controller) { controller.pause(); controller.setVolume(1f) }
            stoppedBySleepKey = mediaKey
            dispatchedEndKey = null
            return ListenEndOutcome.StoppedBySleepTimer
        }
        val decision = resolveListenNaturalEnd(mode, media, queue.state.value.toListenQueueInput(), session.state.value.listenListSelection)
        return applyDecision(controller, mediaKey, mode, decision, toast)
    }

    private fun applyDecision(
        controller: PlaybackController,
        mediaKey: String,
        mode: ListenModeInput,
        decision: ListenTrackDecision,
        toast: (String) -> Unit,
    ): ListenEndOutcome = when (decision) {
        ListenTrackDecision.RepeatSingle -> {
            controller.seekToAndPlay(0L)
            dispatchedEndKey = if (controller.state.value.ended) mediaKey else null
            ListenEndOutcome.RepeatedSingle
        }
        is ListenTrackDecision.PlayPart,
        is ListenTrackDecision.PlayEpisode,
        is ListenTrackDecision.PlayQueueItem -> {
            dispatchedEndKey = mediaKey
            ListenEndOutcome.PlayTarget(decision)
        }
        ListenTrackDecision.ReloadCollection -> if (reloadedCollectionKey != mediaKey) {
            reloadedCollectionKey = mediaKey; dispatchedEndKey = null; ListenEndOutcome.ReloadCollection
        } else {
            dispatchedEndKey = mediaKey
            if (controller.state.value.playWhenReady) controller.pause()
            ListenEndOutcome.Stopped
        }
        ListenTrackDecision.WaitForQueue,
        ListenTrackDecision.WaitForCollection -> {
            dispatchedEndKey = null; ListenEndOutcome.Waiting(decision)
        }
        ListenTrackDecision.StopWithCollectionRetry -> {
            dispatchedEndKey = null
            if (controller.state.value.playWhenReady) controller.pause()
            if (notifiedRetryKey != mediaKey) { notifiedRetryKey = mediaKey; toast(COLLECTION_LOAD_FAILED_TOAST) }
            ListenEndOutcome.StoppedWithCollectionRetry
        }
        ListenTrackDecision.Stop -> {
            dispatchedEndKey = null
            if (mode.singleTrackPlay && controller.state.value.playWhenReady) controller.pause()
            ListenEndOutcome.Stopped
        }
    }

    fun resetAll() {
        dispatchedEndKey = null; stoppedBySleepKey = null
        reloadedCollectionKey = null; notifiedRetryKey = null
    }

    fun resetForNewTrack(newMediaKey: String) {
        if (dispatchedEndKey != newMediaKey) dispatchedEndKey = null
        if (stoppedBySleepKey != newMediaKey) stoppedBySleepKey = null
        if (reloadedCollectionKey != newMediaKey) reloadedCollectionKey = null
        if (notifiedRetryKey != newMediaKey) notifiedRetryKey = null
    }

    fun clearIfMatching(mediaKey: String) {
        if (dispatchedEndKey == mediaKey) dispatchedEndKey = null
        if (stoppedBySleepKey == mediaKey) stoppedBySleepKey = null
        if (notifiedRetryKey == mediaKey) notifiedRetryKey = null
    }
}

internal object UnconfiguredVideoRepository : VideoRepository {
    override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> =
        Outcome.Failure(AppError.Network("unconfigured"))
    override suspend fun related(bvid: String): Outcome<List<VideoItem>> =
        Outcome.Failure(AppError.Network("unconfigured"))
}

internal object UnconfiguredPlaybackRepository : VideoPlaybackRepository {
    override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> =
        Outcome.Failure(AppError.Network("unconfigured"))
    override suspend fun danmaku(cid: Long, durationSec: Int): Outcome<List<DanmakuItem>> =
        Outcome.Failure(AppError.Network("unconfigured"))
    override suspend fun resumePosition(detail: VideoDetail): Outcome<Long> =
        Outcome.Failure(AppError.Network("unconfigured"))
}

fun createStandaloneListenContinuationCoordinator(): ListenContinuationCoordinator {
    val queue = PlaybackQueueStateHolder()
    val session = PlaybackSessionStateHolder(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()))
    val loader = BackgroundQueueLoader(UnconfiguredVideoRepository, UnconfiguredPlaybackRepository, queue)
    return ListenContinuationCoordinator(session = session, queue = queue, loader = loader)
}
