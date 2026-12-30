package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.ListenCurrentMedia
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.listenCurrentMediaFromDetail
import com.aritxonly.bdfun.core.domain.videoPlaybackPages
import com.aritxonly.bdfun.core.model.video.VideoDetail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** [ListenContinuationCoordinator] 内部持有的后台 Floating Disc 监控与切歌执行器（不对外暴露）。 */
internal class ListenDetachedSessionDriver(
    private val owner: ListenContinuationCoordinator,
) {
    private var activeBvid: String = ""
    private var activeDetail: VideoDetail? = null
    private var activeCid: Long = 0L
    private var activeQualityId: Int = 0
    private var detailLoading: Boolean = false
    private var detailFailed: Boolean = false
    private val mediaRevision = MutableStateFlow(0L)

    private var detachedController: PlaybackController? = null
    private var detachedBvid: String = ""
    private var lastProjectedQueue: EffectiveMediaQueue? = null
    private var monitorJob: Job? = null
    private var activeLoadJob: Job? = null

    fun updateActiveMedia(
        bvid: String,
        detail: VideoDetail?,
        cid: Long,
        qualityId: Int,
        loading: Boolean = false,
    ) {
        activeBvid = bvid.ifBlank { detail?.bvid.orEmpty() }
        activeDetail = detail
        if (cid > 0L || detail != null) activeCid = cid
        if (qualityId > 0 || detail != null) activeQualityId = qualityId
        detailLoading = loading
        if (detail != null || loading) detailFailed = false
        mediaRevision.update { it + 1L }
    }

    fun projectQueue(): EffectiveMediaQueue {
        val bvid = detachedBvid.ifBlank { owner.session.state.value.video?.bvid ?: activeDetail?.bvid.orEmpty() }
        val detail = activeDetail?.takeIf { it.bvid == bvid || bvid.isBlank() }
        val pages = detail?.let(::videoPlaybackPages).orEmpty()
        val media = listenCurrentMediaFromDetail(detail, bvid, activeCid, loading = detailLoading, failed = detailFailed)
        return owner.projectMediaQueue(media, pages).also { lastProjectedQueue = it }
    }

    fun enterDetached(
        controller: PlaybackController,
        bvid: String,
        scope: CoroutineScope?,
        onPlayingTick: ((PlaybackSnapshot) -> Unit)?,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ) {
        monitorJob?.cancel()
        activeLoadJob?.cancel()
        detachedController = controller
        detailFailed = false
        val isLive = owner.session.state.value.live.roomId != null
        val resolvedBvid = if (isLive) {
            ""
        } else {
            bvid.ifBlank { activeBvid.ifBlank { owner.session.state.value.video?.bvid.orEmpty() } }
        }
        detachedBvid = resolvedBvid
        if (resolvedBvid.isNotBlank() && owner.mutableModeState.value.bvid != resolvedBvid) {
            val prefs = owner.preferences()
            val ctrlSpeed = controller.state.value.speed.takeIf { it > 0f } ?: prefs.defaultSpeed
            owner.mutableModeState.value = ListenSessionModeState(
                bvid = resolvedBvid,
                cid = activeCid,
                audioOnly = true,
                loopMode = prefs.loopMode.coerceIn(0, 2),
                autoPlayNext = prefs.autoPlayNext,
                speed = ctrlSpeed,
            )
        }
        owner.resetAllEndTracking()
        if (scope != null && resolvedBvid.isNotBlank()) {
            monitorJob = launchObservers(controller, scope, onPlayingTick, onTrackCommitted)
        }
    }

    fun matchesDetachedVideo(bvid: String): Boolean =
        detachedController != null && owner.session.state.value.detached &&
            owner.session.state.value.live.roomId == null && bvid.isNotBlank() && detachedBvid == bvid

    fun reclaimToForeground(bvid: String, controller: PlaybackController?): ListenSessionModeState? {
        if (!matchesDetachedVideo(bvid)) return null
        val ctrl = controller ?: detachedController
        monitorJob?.cancel(); monitorJob = null
        activeLoadJob?.cancel(); activeLoadJob = null
        detachedController = null
        detachedBvid = ""
        lastProjectedQueue = null
        val mode = owner.mutableModeState.value
        if (controller != null) {
            ctrl?.setAudioModeState(userAudioOnly = mode.audioOnly, appInBackground = false, inPip = false)
        }
        return mode
    }

    fun launchSkip(
        scope: CoroutineScope,
        controller: PlaybackController,
        delta: Int,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ) = launchExclusiveLoad(scope) { skip(controller, delta, onTrackCommitted) }

    fun launchSelectQueueItem(
        scope: CoroutineScope,
        controller: PlaybackController,
        index: Int,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ) = launchExclusiveLoad(scope) { selectQueueItem(controller, index, onTrackCommitted) }

    suspend fun skip(
        controller: PlaybackController,
        delta: Int,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ): BackgroundTrack? {
        if (!isDetachedController(controller)) return null
        val d = resolveDetail() ?: return null
        val track = owner.loader.skip(d, activeCid, delta, buildLoadContext()) ?: return null
        commitTrack(controller, track, onTrackCommitted)
        return track
    }

    suspend fun selectQueueItem(
        controller: PlaybackController,
        index: Int,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ): BackgroundTrack? {
        if (!isDetachedController(controller)) return null
        val d = resolveDetail() ?: return null
        val expectedKey = (lastProjectedQueue ?: projectQueue()).targetKeys.getOrNull(index)
        val track = owner.loader.selectQueueIndex(d, activeCid, index, expectedKey, buildLoadContext()) ?: return null
        commitTrack(controller, track, onTrackCommitted)
        return track
    }

    suspend fun handleTrackEnd(
        controller: PlaybackController,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ): ListenEndOutcome {
        if (!isDetachedController(controller)) return ListenEndOutcome.Stopped
        ensureDetailIfNeeded()
        val outcome = owner.evaluateAndApplyTrackEnd(controller, buildListenMedia(), owner.onToast)
        return when (outcome) {
            is ListenEndOutcome.PlayTarget -> {
                val d = resolveDetail()
                if (d == null) {
                    owner.clearDispatchedEnd()
                    detailFailed = true
                    owner.evaluateAndApplyTrackEnd(controller, buildListenMedia(), owner.onToast)
                } else {
                    val track = owner.loader.loadDecision(d, activeCid, outcome.decision, buildLoadContext())
                    if (track != null) commitTrack(controller, track, onTrackCommitted)
                    else owner.clearDispatchedEnd()
                    outcome
                }
            }
            ListenEndOutcome.ReloadCollection -> reloadCollectionAndContinue(controller, onTrackCommitted)
            else -> outcome
        }
    }

    suspend fun preloadNextAudioIfReady(playback: PlaybackSnapshot): Boolean =
        owner.preloadNextAudioIfReady(
            bvid = detachedBvid,
            cid = activeCid,
            detail = activeDetail,
            playing = playback.playing,
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            detached = true,
            currentQuality = activeQualityId,
        )

    fun clear() {
        monitorJob?.cancel(); monitorJob = null
        activeLoadJob?.cancel(); activeLoadJob = null
        detachedController = null; detachedBvid = ""; detailLoading = false; detailFailed = false
        lastProjectedQueue = null
        activeBvid = ""; activeDetail = null; activeCid = 0L; activeQualityId = 0
    }

    private suspend fun reloadCollectionAndContinue(
        controller: PlaybackController,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ): ListenEndOutcome {
        val fresh = owner.loader.reloadDetail(detachedBvid)
        if (!isDetachedController(controller)) return ListenEndOutcome.Stopped
        return if (fresh != null) {
            activeDetail = fresh
            detailLoading = false
            detailFailed = false
            handleTrackEnd(controller, onTrackCommitted)
        } else {
            activeDetail = null
            detailLoading = false
            detailFailed = true
            owner.evaluateAndApplyTrackEnd(controller, buildListenMedia(), owner.onToast)
        }
    }

    private fun commitTrack(
        controller: PlaybackController,
        track: BackgroundTrack,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ) {
        if (!isDetachedController(controller)) return
        activeQualityId = track.requestedQuality ?: activeQualityId
        activeDetail = track.detail
        activeCid = track.cid
        activeBvid = track.detail.bvid
        detachedBvid = track.detail.bvid
        detailLoading = false
        detailFailed = false
        owner.resetAllEndTracking()
        owner.lastPreloadedKey = null
        owner.mutableModeState.update { prev ->
            prev.copy(bvid = track.detail.bvid, cid = track.cid, audioOnly = true)
        }
        val media = listenCurrentMediaFromDetail(track.detail, track.detail.bvid, track.cid)
        owner.session.reconcileListenListSelection(
            track.detail.bvid, media.collectionId, media.collectionStatus, owner.queue.state.value,
        )
        controller.prepare(
            buildPureAudioPlaybackSource(
                track, activeQualityId, owner.preferences().userAgent, owner.mutableModeState.value.speed,
            ),
        )
        owner.session.updateMetadata(
            video = track.detail.toBackgroundVideoItem(track.cid),
            title = track.detail.title,
            author = track.detail.ownerName,
            cover = track.detail.cover,
        )
        onTrackCommitted(track)
    }

    private fun launchObservers(
        controller: PlaybackController,
        scope: CoroutineScope,
        onPlayingTick: ((PlaybackSnapshot) -> Unit)?,
        onTrackCommitted: (BackgroundTrack) -> Unit,
    ): Job = scope.launch {
        launch {
            combine(
                controller.state.map { it.ended }.distinctUntilChanged(),
                owner.queue.state,
                owner.session.state.map { it.listenListSelection }.distinctUntilChanged(),
                owner.mutableModeState,
                mediaRevision,
            ) { ended, q, sel, mode, rev -> listOf(ended, q.generation, q.items.size, q.loadingMore, sel, mode, rev) }
                .distinctUntilChanged()
                .collect {
                    if (!isDetachedController(controller)) return@collect
                    if (!controller.state.value.ended) {
                        owner.clearEndTrackingIfMatching("$detachedBvid:$activeCid")
                    } else if (activeLoadJob?.isActive != true) {
                        launchExclusiveLoad(scope) { handleTrackEnd(controller, onTrackCommitted) }
                    }
                }
        }
        launch {
            controller.state.map { it.playing }.distinctUntilChanged().collectLatest { isPlaying ->
                if (!isPlaying) return@collectLatest
                while (currentCoroutineContext().isActive && isDetachedController(controller)) {
                    val snapshot = controller.refresh()
                    onPlayingTick?.invoke(snapshot)
                    preloadNextAudioIfReady(snapshot)
                    if (!snapshot.playing) break
                    delay(1_000L)
                }
            }
        }
    }

    private fun launchExclusiveLoad(scope: CoroutineScope, block: suspend () -> Unit) {
        activeLoadJob?.cancel()
        activeLoadJob = scope.launch { block() }
    }

    private suspend fun ensureDetailIfNeeded() {
        val mode = owner.currentModeInput()
        val needsDetail = (mode.autoPlayNext || owner.session.state.value.sleepTimer.mode == SleepTimerMode.AfterCurrentTrack) &&
            !mode.singleTrackPlay && mode.loopMode != 1
        if (needsDetail && activeDetail?.takeIf { it.bvid == detachedBvid } == null &&
            !detailLoading && !detailFailed && detachedBvid.isNotBlank()
        ) {
            val loaded = owner.loader.reloadDetail(detachedBvid)
            if (loaded != null) {
                activeDetail = loaded
                if (activeCid <= 0L) activeCid = loaded.cid
            } else {
                detailFailed = true
            }
        }
    }

    private suspend fun resolveDetail(): VideoDetail? {
        activeDetail?.takeIf { it.bvid == detachedBvid }?.let { return it }
        if (detachedBvid.isBlank() || detailLoading) return null
        return owner.loader.reloadDetail(detachedBvid)?.also { loaded ->
            activeDetail = loaded
            detailFailed = false
            if (activeCid <= 0L) activeCid = loaded.cid
        }
    }

    private fun buildListenMedia(): ListenCurrentMedia = listenCurrentMediaFromDetail(
        detail = activeDetail?.takeIf { it.bvid == detachedBvid },
        bvid = detachedBvid,
        cid = activeCid,
        loading = detailLoading,
        failed = detailFailed,
    )

    private fun buildLoadContext(): BackgroundLoadContext {
        val prefs = owner.preferences()
        val mode = owner.currentModeInput()
        val baseQuality = activeQualityId.takeIf { it > 0 } ?: prefs.defaultQuality()
        return BackgroundLoadContext(
            quality = baseQuality, codec = prefs.codec, cdn = prefs.cdn,
            loopMode = mode.loopMode, audioOnly = mode.audioOnly,
            autoPlayNext = mode.autoPlayNext, singleTrackPlay = mode.singleTrackPlay,
            explicitSelection = owner.session.state.value.listenListSelection,
        )
    }

    private fun isDetachedController(controller: PlaybackController): Boolean =
        detachedController === controller && owner.session.state.value.detached
}
