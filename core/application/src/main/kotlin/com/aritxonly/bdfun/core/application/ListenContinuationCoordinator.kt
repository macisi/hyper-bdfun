package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 统一前台 Player Page 与后台 Floating Disc（Background Hand-Off）的听视频续播深模块：
 * - 单一 [ListenModeInput] 真相与原地保活的会话模式状态；
 * - 统一播完状态机（定时关闭、单曲循环、合集重载、合集加载等待/失败提示、跨稿件续播）；
 * - 统一手动上一曲/下一曲与系统媒体队列点选直达；
 * - 统一剩余 15 秒纯音频预加载（区分 Wi-Fi / 移动网络默认清晰度与完整去重键）。
 */
class ListenContinuationCoordinator(
    val session: PlaybackSessionStateHolder,
    val queue: PlaybackQueueStateHolder,
    internal val loader: BackgroundQueueLoader,
    internal val preferences: () -> ListenStreamPreferences = { ListenStreamPreferences() },
    private val preloadSink: AudioPreloadSink = AudioPreloadSink { _, _ -> },
    internal val onToast: (String) -> Unit = {},
) {
    internal val mutableModeState = MutableStateFlow(ListenSessionModeState())
    val modeState: StateFlow<ListenSessionModeState> = mutableModeState.asStateFlow()

    private val detachedDriver = ListenDetachedSessionDriver(this)
    private val endTracker = ListenTrackEndTracker()

    private var sessionGeneration: Long = 0L
    private var pendingAudioAutoPlayOverride: Boolean = false
    internal var lastPreloadedKey: String? = null

    fun currentSessionGeneration(): Long = sessionGeneration

    fun ownsForegroundController(controller: PlaybackController?): Boolean =
        !session.state.value.detached &&
            (controller == null || session.controller == null || session.controller === controller)

    fun currentModeInput(): ListenModeInput {
        val base = mutableModeState.value
        val effective = if (session.state.value.detached) base.copy(autoPlayNext = preferences().autoPlayNext) else base
        return effective.toModeInput()
    }

    fun currentListenPlayMode(): ListenPlayMode = mutableModeState.value.currentListenPlayMode()

    fun effectiveScope(media: ListenCurrentMedia): ListenEffectiveScope =
        resolveListenEffectiveScope(currentModeInput(), media, queue.state.value.toListenQueueInput(), session.state.value.listenListSelection)

    fun loopScopeLabel(media: ListenCurrentMedia): String? =
        resolveListenLoopScopeLabel(currentModeInput(), media, queue.state.value.toListenQueueInput(), session.state.value.listenListSelection)

    fun resolveStepDecision(delta: Int, media: ListenCurrentMedia): ListenTrackDecision =
        resolveListenManualStep(delta, currentModeInput(), media, queue.state.value.toListenQueueInput(), session.state.value.listenListSelection)

    fun hasPrevious(media: ListenCurrentMedia): Boolean = resolveStepDecision(-1, media).isPlayableTarget()

    fun hasNext(media: ListenCurrentMedia): Boolean = resolveStepDecision(1, media).isPlayableTarget()

    fun projectMediaQueue(media: ListenCurrentMedia, pages: List<VideoPage>): EffectiveMediaQueue =
        buildEffectiveMediaQueue(currentModeInput(), media, pages, queue.state.value, session.state.value.listenListSelection)

    fun projectDetachedQueue(): EffectiveMediaQueue = detachedDriver.projectQueue()

    fun openForegroundSession(
        bvid: String,
        cid: Long = 0L,
        reclaimed: Boolean = false,
        defaults: ListenForegroundDefaults? = null,
        fallbackInitialAudioOnly: () -> Boolean = { defaults?.initialAudioOnly ?: preferences().initialAudioOnly() },
    ): ListenSessionModeState {
        val gen = ++sessionGeneration
        val current = mutableModeState.value
        if (reclaimed && bvid.isNotBlank() && current.bvid == bvid) {
            pendingAudioAutoPlayOverride = false
            val updated = if (cid > 0L && current.cid != cid) current.copy(cid = cid) else current
            mutableModeState.value = updated
            return updated
        }
        val pendingAudio = session.consumeNextEntryAudioOnly()
        val carryOverride = pendingAudio && (current.audioAutoPlayOverride || pendingAudioAutoPlayOverride)
        pendingAudioAutoPlayOverride = false
        val prefs = preferences()
        val next = ListenSessionModeState(
            bvid = bvid,
            cid = cid,
            audioOnly = pendingAudio || fallbackInitialAudioOnly(),
            loopMode = (defaults?.loopMode ?: prefs.loopMode).coerceIn(0, 2),
            autoPlayNext = defaults?.autoPlayNext ?: prefs.autoPlayNext,
            audioSingleTrackPlay = false,
            audioAutoPlayOverride = carryOverride && gen > 0L,
            speed = defaults?.speed ?: prefs.defaultSpeed,
        )
        mutableModeState.value = next
        endTracker.resetForNewTrack("$bvid:$cid")
        return next
    }

    fun syncForegroundMode(state: ListenSessionModeState, controller: PlaybackController? = null): Boolean {
        if (!ownsForegroundController(controller)) return false
        val previous = mutableModeState.value
        if (previous.bvid != state.bvid || previous.cid != state.cid) {
            endTracker.resetForNewTrack("${state.bvid}:${state.cid}")
        }
        mutableModeState.value = state.copy(loopMode = state.loopMode.coerceIn(0, 2))
        return true
    }

    fun onForegroundDetached(detachedGeneration: Long) {
        if (session.state.value.detached || detachedGeneration != sessionGeneration) return
        if (session.hasPendingNextEntryAudioOnly()) {
            pendingAudioAutoPlayOverride = mutableModeState.value.audioAutoPlayOverride || pendingAudioAutoPlayOverride
        } else {
            pendingAudioAutoPlayOverride = false
        }
        loader.invalidate()
        endTracker.resetAll()
        lastPreloadedKey = null
        mutableModeState.value = ListenSessionModeState()
    }

    fun cycleListenPlayMode(): ListenPlayMode {
        val (updated, next) = mutableModeState.value.cycledListenPlayMode()
        mutableModeState.value = updated
        return next
    }

    fun updateActiveMedia(
        bvid: String,
        detail: VideoDetail?,
        cid: Long,
        qualityId: Int,
        detailLoading: Boolean = false,
    ) = detachedDriver.updateActiveMedia(bvid, detail, cid, qualityId, detailLoading)

    fun willContinueOnEnd(
        ended: Boolean,
        media: ListenCurrentMedia,
        mode: ListenModeInput = currentModeInput(),
    ): Boolean = endTracker.willContinue(ended, media, mode, session, queue)

    fun handleForegroundTrackEnd(
        controller: PlaybackController,
        media: ListenCurrentMedia,
        navigator: ForegroundTrackNavigator,
        toast: ((String) -> Unit)? = null,
    ): ListenEndOutcome {
        if (!ownsForegroundController(controller)) return ListenEndOutcome.NotEnded
        val outcome = evaluateAndApplyTrackEnd(controller, media, toast ?: onToast)
        when (outcome) {
            is ListenEndOutcome.PlayTarget -> dispatchEndTargetForeground(controller, outcome.decision, media, navigator)
            ListenEndOutcome.ReloadCollection -> navigator.reloadDetail()
            else -> Unit
        }
        return outcome
    }

    fun stepForeground(delta: Int, media: ListenCurrentMedia, navigator: ForegroundTrackNavigator): Boolean =
        dispatchForegroundDecision(resolveStepDecision(delta, media), media, navigator)

    fun selectForegroundQueueIndex(
        index: Int,
        media: ListenCurrentMedia,
        pages: List<VideoPage>,
        navigator: ForegroundTrackNavigator,
        projected: EffectiveMediaQueue? = null,
    ): Boolean {
        val effective = projected ?: projectMediaQueue(media, pages)
        val decision = resolveQueueIndexDecision(index, effective, media, pages, queue.state.value)
        return dispatchForegroundDecision(decision, media, navigator)
    }

    fun dispatchForegroundDecision(
        decision: ListenTrackDecision,
        media: ListenCurrentMedia,
        navigator: ForegroundTrackNavigator,
        audioOnly: Boolean = currentModeInput().audioOnly,
    ): Boolean = when (decision) {
        is ListenTrackDecision.PlayPart -> { navigator.selectPage(decision.page); true }
        is ListenTrackDecision.PlayEpisode -> {
            val idx = media.episodes.indexOfFirst { it.bvid == decision.episode.bvid && it.cid == decision.episode.cid }.coerceAtLeast(0)
            navigator.selectPage(decision.episode.toListenSwitchPage(idx))
            true
        }
        is ListenTrackDecision.PlayQueueItem -> {
            val normalized = normalizeListenQueueVideo(decision.item, audioOnly)
            val sameTrack = normalized.bvid == media.bvid && (normalized.cid <= 0L || normalized.cid == media.cid)
            if (sameTrack) {
                queue.commitTarget(decision.trackKey, decision.targetIndex); true
            } else if (navigator.openVideo(normalized)) {
                if (audioOnly) {
                    pendingAudioAutoPlayOverride = mutableModeState.value.audioAutoPlayOverride || pendingAudioAutoPlayOverride
                    session.requestNextEntryAudioOnly()
                }
                queue.commitTarget(decision.trackKey, decision.targetIndex); true
            } else false
        }
        ListenTrackDecision.ReloadCollection -> { navigator.reloadDetail(); true }
        else -> false
    }

    fun enterDetached(
        controller: PlaybackController,
        bvid: String,
        scope: CoroutineScope? = null,
        onPlayingTick: ((PlaybackSnapshot) -> Unit)? = null,
        onTrackCommitted: (BackgroundTrack) -> Unit = {},
    ) = detachedDriver.enterDetached(controller, bvid, scope, onPlayingTick, onTrackCommitted)

    fun matchesDetachedVideo(bvid: String): Boolean = detachedDriver.matchesDetachedVideo(bvid)

    fun reclaimToForeground(bvid: String, controller: PlaybackController? = null): ListenSessionModeState? =
        detachedDriver.reclaimToForeground(bvid, controller)

    fun launchDetachedSkip(scope: CoroutineScope, controller: PlaybackController, delta: Int, onTrackCommitted: (BackgroundTrack) -> Unit = {}) =
        detachedDriver.launchSkip(scope, controller, delta, onTrackCommitted)

    fun launchDetachedSelectQueueItem(
        scope: CoroutineScope,
        controller: PlaybackController,
        index: Int,
        onTrackCommitted: (BackgroundTrack) -> Unit = {},
    ) = detachedDriver.launchSelectQueueItem(scope, controller, index, onTrackCommitted)

    suspend fun skipDetached(controller: PlaybackController, delta: Int, onTrackCommitted: (BackgroundTrack) -> Unit = {}) =
        detachedDriver.skip(controller, delta, onTrackCommitted)

    suspend fun selectDetachedQueueItem(controller: PlaybackController, index: Int, onTrackCommitted: (BackgroundTrack) -> Unit = {}) =
        detachedDriver.selectQueueItem(controller, index, onTrackCommitted)

    suspend fun handleDetachedTrackEnd(controller: PlaybackController, onTrackCommitted: (BackgroundTrack) -> Unit = {}) =
        detachedDriver.handleTrackEnd(controller, onTrackCommitted)

    suspend fun preloadDetachedNextAudioIfReady(playback: PlaybackSnapshot): Boolean =
        detachedDriver.preloadNextAudioIfReady(playback)

    suspend fun preloadNextAudioIfReady(
        bvid: String,
        cid: Long,
        detail: VideoDetail? = null,
        playing: Boolean,
        positionMs: Long,
        durationMs: Long,
        detached: Boolean = false,
        currentQuality: Int? = null,
        mode: ListenModeInput = currentModeInput(),
        explicit: ListenListSelection = session.state.value.listenListSelection,
    ): Boolean {
        if (!detached && !mode.audioOnly) return false
        if (!playing || bvid.isBlank() || cid <= 0L || durationMs <= 20_000L) return false
        if ((durationMs - positionMs) !in 1L..15_000L) return false
        val prefs = preferences()
        val baseQuality = currentQuality?.takeIf { it > 0 } ?: prefs.defaultQuality()
        val qState = queue.state.value
        val key = "$bvid:$cid:${mode.loopMode}:${mode.autoPlayNext}:${mode.singleTrackPlay}:" +
            "$explicit:$baseQuality:${qState.generation}:${qState.shuffleEnabled}"
        if (lastPreloadedKey == key) return false
        if (mode.singleTrackPlay || mode.loopMode == 1 || !mode.autoPlayNext) {
            lastPreloadedKey = key
            return false
        }
        val resolvedDetail = detail?.takeIf { it.bvid == bvid } ?: loader.reloadDetail(bvid) ?: return false
        lastPreloadedKey = key
        val loadCtx = BackgroundLoadContext(
            quality = baseQuality, codec = prefs.codec, cdn = prefs.cdn,
            loopMode = mode.loopMode, audioOnly = mode.audioOnly,
            autoPlayNext = mode.autoPlayNext, singleTrackPlay = mode.singleTrackPlay,
            explicitSelection = explicit,
        )
        val nextTrack = loader.preloadNextAudioTrack(resolvedDetail, cid, loadCtx) ?: return false
        val source = buildPureAudioPlaybackSource(nextTrack, baseQuality, prefs.userAgent, mutableModeState.value.speed)
        preloadSink.preload("${nextTrack.detail.bvid}:${nextTrack.cid}", source)
        return true
    }

    fun clearAll() {
        sessionGeneration++
        pendingAudioAutoPlayOverride = false
        detachedDriver.clear()
        loader.invalidate()
        endTracker.resetAll()
        lastPreloadedKey = null
        mutableModeState.value = ListenSessionModeState()
    }

    internal fun evaluateAndApplyTrackEnd(
        controller: PlaybackController,
        media: ListenCurrentMedia,
        toast: (String) -> Unit,
    ): ListenEndOutcome = endTracker.evaluateAndApply(controller, media, currentModeInput(), session, queue, toast)

    private fun dispatchEndTargetForeground(
        controller: PlaybackController,
        decision: ListenTrackDecision,
        media: ListenCurrentMedia,
        navigator: ForegroundTrackNavigator,
    ) = when (decision) {
        is ListenTrackDecision.PlayPart -> navigator.selectPage(decision.page)
        is ListenTrackDecision.PlayEpisode -> {
            val idx = media.episodes.indexOfFirst { it.bvid == decision.episode.bvid && it.cid == decision.episode.cid }.coerceAtLeast(0)
            navigator.selectPage(decision.episode.toListenSwitchPage(idx))
        }
        is ListenTrackDecision.PlayQueueItem -> {
            val audioOnly = currentModeInput().audioOnly
            if (audioOnly) pendingAudioAutoPlayOverride = mutableModeState.value.audioAutoPlayOverride || pendingAudioAutoPlayOverride
            val next = normalizeListenQueueVideo(decision.item, audioOnly)
            controller.acknowledgeEnd()
            navigator.requestAutoNextTarget(ListenAutoNextTarget(next, decision.trackKey, decision.targetIndex))
        }
        else -> Unit
    }

    internal fun clearDispatchedEnd() { endTracker.dispatchedEndKey = null }

    internal fun resetAllEndTracking() = endTracker.resetAll()

    internal fun clearEndTrackingIfMatching(mediaKey: String) = endTracker.clearIfMatching(mediaKey)
}
