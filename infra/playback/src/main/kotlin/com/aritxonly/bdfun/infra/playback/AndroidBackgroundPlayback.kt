package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.aritxonly.bdfun.core.application.BackgroundLoadContext
import com.aritxonly.bdfun.core.application.BackgroundTrack
import com.aritxonly.bdfun.core.application.EffectiveMediaQueue
import com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment
import com.aritxonly.bdfun.core.application.MediaQueueEntry
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 原生播放器/token、后台交接和释放线程归平台层，应用壳只提供配置与UI投影。 */
open class AndroidBackgroundPlayback(
    protected val session: com.aritxonly.bdfun.core.application.PlaybackSessionStateHolder,
    private val queue: com.aritxonly.bdfun.core.application.BackgroundQueueLoader,
    private val ports: BackgroundPlaybackPlatformPorts,
    private val queueState: PlaybackQueueStateHolder? = null,
) : com.aritxonly.bdfun.core.application.BackgroundDiscPlayback, ForegroundPlaybackAttachment {

    override val playbackSnapshot get() = session.controller?.refresh() ?: session.state.value.playback
    override val state get() = session.state
    // app的Compose投影覆写这两个接缝，保持原读取与同步更新时机。
    protected open val snapshot get() = session.state.value
    protected open fun sync() {}
    protected open fun onSessionMetadataChanged(detail: VideoDetail?, cid: Long) {}
    val fullscreen get() = snapshot.fullscreen
    override fun updateFullscreen(owner: Any, value: Boolean) { session.setFullscreen(owner, value); sync() }
    val active get() = snapshot.active
    val detached get() = snapshot.detached
    val liveActive get() = snapshot.live.roomId != null
    override val playing get() = snapshot.playback.playing
    override val positionMs get() = snapshot.playback.positionMs
    override val durationMs get() = snapshot.playback.durationMs
    override var video: VideoItem?
        get() = snapshot.video
        set(value) { session.updateMetadata(value, title, author, cover); sync() }
    override var title: String
        get() = snapshot.title
        set(value) { session.updateMetadata(video, value, author, cover); sync() }
    override var author: String
        get() = snapshot.author
        set(value) { session.updateMetadata(video, title, value, cover); sync() }
    override var cover: String
        get() = snapshot.cover
        set(value) { session.updateMetadata(video, title, author, value); sync() }
    override val shareUrl: String
        get() = snapshot.live.roomId?.takeIf { it > 0L }?.let { "https://live.bilibili.com/$it" }
            ?: video?.bvid?.takeIf { it.isNotBlank() }?.let { "https://www.bilibili.com/video/$it" }.orEmpty()
    override val queueEntries: List<MediaQueueEntry>
        get() = projectDetachedQueue().entries
    override val queueIndex: Int
        get() = projectDetachedQueue().currentIndex

    private fun projectDetachedQueue(): EffectiveMediaQueue = buildDetachedQueueSnapshot(
        detail = detail,
        currentCid = currentCid,
        queueState = queueState?.state?.value,
        currentBvid = video?.bvid,
        handedOff = handedOffState,
        settings = ports.settings(),
        sessionSelection = session.state.value.listenListSelection,
    ).also { lastProjectedQueue = it }

    private var detail: VideoDetail? = null
    private var currentCid: Long = 0L
    private var qualityId: Int = 0

    private var token: Any? = null
    fun ownsForeground(host: Any): Boolean =
        (token as? com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner)?.host === host &&
            !session.state.value.detached
    val foregroundHostClassName: String?
        get() = (token as? com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner)
            ?.takeUnless { session.state.value.detached }?.host?.javaClass?.name

    private var actions: ForegroundPlaybackAttachment.Actions? = null
    private var appContext: Context? = null

    private var detachedPlayer: PlaybackController? = null
    private var detachedScope: CoroutineScope? = null
    private var handedOffState: com.aritxonly.bdfun.core.application.HandedOffPlaybackState? = null
    private var lastProjectedQueue: EffectiveMediaQueue? = null
    private var activeSkipJob: Job? = null
    private var preloadedNextForKey: String? = null
    private var handledEndMediaKey: String? = null

    /**
     * 播放器释放单独放到后台线程：Media3 的 release() 会等待内部播放线程收尾，
     * 在部分机型/网络状态下会阻塞好几秒。放在主线程就会出现“上滑后整页顿住”。
     */
    private val teardownExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "bdFun-player-teardown").apply { isDaemon = true }
    }

    override fun attach(token: Any, playback: PlaybackController, actions: ForegroundPlaybackAttachment.Actions) {
        this.token = token
        this.actions = actions
        playback.setBackgroundAudioOnly(false)
        session.attach(token, playback)
        sync()
    }

    override fun detach(token: Any) {
        if (this.token !== token) return
        this.token = null
        if (detached || session.state.value.handOffRequested) {
            session.detach(token)
            actions = null
            return
        }
        session.detach(token)
        clearState()
    }

    fun updateInfo(video: VideoItem?, title: String, author: String, cover: String) {
        this.video = video
        this.title = title
        this.author = author
        this.cover = cover
    }

    fun updateLiveInfo(roomId: Long, title: String, author: String, cover: String) {
        session.updateLiveMetadata(roomId, title, author, cover); sync()
    }

    fun adoptLive(exo: PlaybackController, roomId: Long, title: String, author: String, cover: String, context: Context, audioOnly: Boolean = false) {
        if (detached) stopDetached()
        session.updateLiveMetadata(roomId, title, author, cover); sync()
        adopt(exo, context)
        session.setLiveAudioOnly(audioOnly); sync()
    }

    fun updateSession(
        video: VideoItem?,
        detail: VideoDetail?,
        currentCid: Long,
        qualityId: Int,
    ) {
        if (video != null) this.video = video
        this.detail = detail
        this.currentCid = currentCid
        this.qualityId = qualityId
        onSessionMetadataChanged(detail, currentCid)
    }

    private fun traceVideoExit(event: String) {
        ports.trace("VIDEO_EXIT", event)
        if (ports.debug) ports.debugLog("VIDEO_EXIT", event)
    }

    /** 视频页按返回时调用：先标记“要交棒”，随后正常 finish 让系统播一镜到底退出动画。 */
    fun requestHandOff() {
        traceVideoExit("requestHandOff detached=$detached active=$active bvid=${video?.bvid}")
        session.requestHandOff(); sync()
    }

    fun cancelHandOff() {
        traceVideoExit("cancelHandOff wasRequested=${session.state.value.handOffRequested} detached=$detached bvid=${video?.bvid}")
        session.cancelHandOff(); sync()
    }

    fun cancelHandOff(player: PlaybackController) {
        if (!session.shouldHandOff(player)) return
        cancelHandOff()
    }

    fun shouldHandOff(): Boolean = session.state.value.handOffRequested
    fun shouldHandOff(player: PlaybackController): Boolean = session.shouldHandOff(player)

    /** 把仍在使用中的 ExoPlayer 交给后台。必须在 exo.release() 之前调用。 */
    fun adopt(
        exo: PlaybackController,
        context: Context,
        handedOff: com.aritxonly.bdfun.core.application.HandedOffPlaybackState? = null,
    ) {
        if (detached) {
            traceVideoExit("adopt-dropped alreadyDetached=true id=${System.identityHashCode(exo)}")
            // 后台槽位已被释放：不能把传进来的播放器静默丢掉（会连同解码器泄漏）。
            runCatching { exo.release() }
            return
        }
        traceVideoExit("adopt id=${System.identityHashCode(exo)} bvid=${video?.bvid} pos=${exo.refresh().positionMs}")
        handedOffState = handedOff
        if (handedOff != null && handedOff.listenListSelection != ListenListSelection.Auto) {
            session.setListenListSelection(handedOff.listenListSelection)
        }
        session.adopt(exo); sync()
        session.cancelHandOff(); sync()
        exo.setBackgroundAudioOnly(true)
        actions = null
        appContext = context.applicationContext
        detachedPlayer = exo
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        detachedScope = scope
        activeSkipJob = null
        preloadedNextForKey = null
        handledEndMediaKey = null
        launchDetachedMonitoring(
            exo = exo,
            scope = scope,
            isCurrent = { detachedPlayer === exo && detached },
            endKeyProvider = { "${detail?.bvid.orEmpty()}:$currentCid" },
            isSkipActive = { activeSkipJob?.isActive == true },
            readHandledEndKey = { handledEndMediaKey },
            writeHandledEndKey = { handledEndMediaKey = it },
            onTrackEnd = {
                val s = ports.settings()
                val loadCtx = buildDetachedLoadContext(qualityId, handedOffState, s, session.state.value.listenListSelection)
                handleDetachedTrackEnd(exo, scope, loadCtx, s)
            },
            onPlayingTick = { playback ->
                if (ports.debug) {
                    ports.debugLog("BGP_STATE", "id=${System.identityHashCode(exo)} position=${playback.positionMs} playing=${playback.playing} speed=${playback.speed}")
                }
                val s = ports.settings()
                val loadCtx = buildDetachedLoadContext(qualityId, handedOffState, s, session.state.value.listenListSelection)
                preloadedNextForKey = preloadNextDetachedAudioIfReady(
                    appContext, playback, detail, currentCid,
                    preloadedNextForKey, queue, loadCtx, ports.userAgent,
                )
            },
        )
        startKeepAlive(context)
    }

    private fun handleDetachedTrackEnd(
        exo: PlaybackController,
        scope: CoroutineScope,
        loadCtx: BackgroundLoadContext,
        settings: com.aritxonly.bdfun.core.domain.PlaybackSettings,
    ) {
        when (val endDecision = resolveDetachedTrackEndAction(
            session, exo, detail, currentCid, handedOffState, settings, queueState?.state?.value,
        )) {
            is DetachedEndDecision.PlayDecision -> launchDetachedTrackLoad(exo, scope) {
                detail?.let { d -> queue.loadDecision(d, currentCid, endDecision.decision, loadCtx) }
            }
            DetachedEndDecision.ReloadCollection -> launchCollectionReload(exo, scope, loadCtx)
            else -> Unit
        }
    }

    /** 判定当前后台唱片里是否正播着目标视频，供新开 VideoActivity 决定无损回收还是销毁重建。 */
    fun matchesDetachedVideo(bvid: String): Boolean =
        detached && detachedPlayer != null && bvid.isNotBlank() &&
            !liveActive && handedOffState?.bvid == bvid

    /** 从后台唱片无损回收正在播的同一视频播放器，并还原交接前的听视频/播放模式状态。 */
    fun reclaim(bvid: String): com.aritxonly.bdfun.core.application.ReclaimedPlayback? {
        if (!matchesDetachedVideo(bvid)) return null
        val exo = detachedPlayer ?: return null
        val saved = handedOffState ?: com.aritxonly.bdfun.core.application.HandedOffPlaybackState(bvid = bvid)
        traceVideoExit("reclaim id=${System.identityHashCode(exo)} bvid=$bvid audioOnly=${saved.audioOnly}")
        detachedScope?.cancel()
        detachedScope = null
        detachedPlayer = null
        handedOffState = null
        session.attach(this, exo)
        sync()
        exo.setAudioModeState(userAudioOnly = saved.audioOnly, appInBackground = false, inPip = false)
        return com.aritxonly.bdfun.core.application.ReclaimedPlayback(exo, saved)
    }

    fun startKeepAlive(context: Context) {
        appContext = context.applicationContext
        if (!PlaybackNotificationArbiter.reserveServiceStart()) return
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, ports.serviceClass).setAction(ports.startAction))
        }.onFailure { PlaybackNotificationArbiter.cancelFailedStart(context) }
    }

    fun stopKeepAlive() {
        if (detached) return
        val ctx = appContext ?: return
        if (PlaybackNotificationArbiter.stopService(ctx)) runCatching { ctx.stopService(Intent(ctx, ports.serviceClass)) }
    }

    override fun next() { if (detached) skipDetached(1) else actions?.next() }
    override fun previous() { if (detached) skipDetached(-1) else actions?.previous() }

    override fun togglePlayPause() {
        val exo = detachedPlayer
        if (detached && exo != null) {
            // 播完后 playWhenReady 仍是 true，按它判会变成“再暂停一次”，这里要能重播。
            val tick = exo.refresh()
            if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) exo.pause() else exo.play()
        } else actions?.togglePlayPause()
    }

    override fun boostStart() {
        if (detached) {
            detachedPlayer?.let { exo -> if (exo.refresh().playing) exo.setSpeed(ports.settings().boostDefaultSpeed) }
        } else actions?.boostStart()
    }

    override fun boostEnd() {
        if (detached) detachedPlayer?.setSpeed(ports.settings().defaultPlaybackSpeed) else actions?.boostEnd()
    }

    /** 唱片上旋转手指调进度。 */
    override fun seekTo(ms: Long) {
        val max = durationMs.coerceAtLeast(0L)
        val target = if (max > 0L) ms.coerceIn(0L, max) else ms.coerceAtLeast(0L)
        if (detached) detachedPlayer?.seekTo(target) else actions?.seekTo(target)
    }

    override fun selectQueueItem(index: Int) {
        if (!detached) { actions?.selectQueueItem(index); return }
        val exo = detachedPlayer ?: return; val d = detail ?: return; val scope = detachedScope ?: return
        val expectedKey = lastProjectedQueue?.targetKeys?.getOrNull(index)
        val loadCtx = buildDetachedLoadContext(qualityId, handedOffState, ports.settings(), session.state.value.listenListSelection)
        launchDetachedTrackLoad(exo, scope) {
            queue.selectQueueIndex(d, currentCid, index, expectedKey, loadCtx)
        }
    }

    /** 上滑退出：停掉后台播放器和常驻通知。 */
    override fun exit() {
        ports.trace("BGP", "exit() detached=$detached actions=${actions != null}")
        if (detached) stopDetached() else { actions?.exit(); clearState() }
        ports.trace("BGP", "exit() done")
    }

    /** 打开新视频或单击唱片前调用：释放后台播放器，避免两路声音。 */
    fun stopDetached() {
        if (!detached) return
        traceVideoExit("stopDetached bvid=${video?.bvid} active=$active")
        val t0 = SystemClock.elapsedRealtime()
        val exo = detachedPlayer; val scope = detachedScope
        detachedPlayer = null; detachedScope = null; handedOffState = null
        session.cancelHandOff(); sync(); clearState()
        ports.trace("BGP", "stopDetached: state cleared in ${SystemClock.elapsedRealtime() - t0}ms")
        // 暂停在主线程立刻止声，耗时的 ExoPlayer.release() 放后台线程执行。
        teardownDetachedControllerAsync(teardownExecutor, exo, scope, t0, ports.trace)
    }

    private fun clearState() {
        activeSkipJob?.cancel(); activeSkipJob = null; lastProjectedQueue = null
        queue.invalidate(); token = null; actions = null; session.clear(); sync(); stopKeepAlive()
        detail = null; currentCid = 0L; qualityId = 0; handedOffState = null; preloadedNextForKey = null; handledEndMediaKey = null
    }

    private fun skipDetached(delta: Int) {
        val exo = detachedPlayer ?: return; val d = detail ?: return; val scope = detachedScope ?: return
        val loadCtx = buildDetachedLoadContext(qualityId, handedOffState, ports.settings(), session.state.value.listenListSelection)
        launchDetachedTrackLoad(exo, scope) {
            queue.skip(d, currentCid, delta, loadCtx)
        }
    }

    private fun launchDetachedTrackLoad(exo: PlaybackController, scope: CoroutineScope, block: suspend () -> BackgroundTrack?) {
        activeSkipJob?.cancel()
        activeSkipJob = scope.launch {
            val track = block() ?: return@launch
            commitDetachedTrack(exo, track)
        }
    }

    private fun launchCollectionReload(exo: PlaybackController, scope: CoroutineScope, loadCtx: BackgroundLoadContext) {
        val bvid = detail?.bvid?.takeIf { it.isNotBlank() } ?: return
        launchDetachedTrackLoad(exo, scope) {
            val fresh = queue.reloadDetail(bvid) ?: return@launchDetachedTrackLoad null
            if (detachedPlayer !== exo || !detached) return@launchDetachedTrackLoad null
            detail = fresh
            val next = resolveDetachedTrackEndAction(
                session, exo, fresh, currentCid, handedOffState, ports.settings(), queueState?.state?.value,
            )
            if (next is DetachedEndDecision.PlayDecision) queue.loadDecision(fresh, currentCid, next.decision, loadCtx) else null
        }
    }

    private fun commitDetachedTrack(exo: PlaybackController, track: BackgroundTrack) {
        if (detachedPlayer !== exo || !detached) return
        qualityId = track.requestedQuality ?: qualityId
        exo.prepare(detachedTrackSource(track, qualityId, ports.userAgent, audioOnly = true))
        detail = track.detail; currentCid = track.cid
        preloadedNextForKey = null; handledEndMediaKey = null
        handedOffState = com.aritxonly.bdfun.core.application.nextHandedOffStateForSkippedTrack(
            handedOffState, track.detail.bvid, track.cid, track.audioUrl)
        title = track.detail.title; author = track.detail.ownerName; cover = track.detail.cover
        video = track.detail.toBackgroundVideoItem(currentCid)
        onSessionMetadataChanged(detail, currentCid)
    }
}
