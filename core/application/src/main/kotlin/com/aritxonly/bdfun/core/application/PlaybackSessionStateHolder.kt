package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.SleepTimerState
import com.aritxonly.bdfun.core.domain.shouldClearExplicitSelection
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LiveSessionInfo(val roomId: Long? = null, val audioOnly: Boolean = false)

data class PlaybackSessionState(
    val fullscreen: Boolean = false, val active: Boolean = false, val detached: Boolean = false, val handOffRequested: Boolean = false,
    val video: VideoItem? = null, val live: LiveSessionInfo = LiveSessionInfo(),
    val title: String = "", val author: String = "", val cover: String = "",
    val playback: PlaybackSnapshot = PlaybackSnapshot(),
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val listenListSelection: ListenListSelection = ListenListSelection.Auto,
)

/** 唯一的进程播放会话；旧页面退场不能清掉新页面，交接前后的进度来自同一控制器。 */
class PlaybackSessionStateHolder(private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(PlaybackSessionState())
    val state = mutableState.asStateFlow()
    private var owner: Any? = null
    private var binding: Job? = null
    private var revision = 0L
    private var pendingAudioOnlyEntry = false
    var controller: PlaybackController? = null
        private set

    private val sleepTimerCoordinator = SleepTimerCoordinator(
        scope = scope,
        controllerProvider = { controller },
        onStateChanged = { next -> mutableState.update { it.copy(sleepTimer = next) } },
    )

    fun setSleepTimerListener(listener: ((String) -> Unit)?) {
        sleepTimerCoordinator.setOnTriggeredListener(listener)
    }

    fun setSleepTimerCountdown(deadlineMs: Long) {
        sleepTimerCoordinator.setCountdown(deadlineMs)
    }

    fun setSleepTimerMode(mode: SleepTimerMode, deadlineMs: Long = 0L) {
        sleepTimerCoordinator.setMode(mode, deadlineMs)
    }

    fun setListenListSelection(selection: ListenListSelection) {
        mutableState.update { it.copy(listenListSelection = selection) }
    }

    fun clearListenListSelection() {
        mutableState.update { it.copy(listenListSelection = ListenListSelection.Auto) }
    }

    fun reconcileListenListSelection(
        bvid: String,
        collectionId: String?,
        collectionStatus: ListenCollectionLoadStatus,
        queue: PlaybackQueueState,
    ) {
        mutableState.update { current ->
            if (shouldClearExplicitSelection(
                    selection = current.listenListSelection,
                    currentBvid = bvid,
                    currentCollectionId = collectionId,
                    collectionStatus = collectionStatus,
                    queue = queue.toListenQueueInput(),
                )
            ) {
                current.copy(listenListSelection = ListenListSelection.Auto)
            } else {
                current
            }
        }
    }

    fun clearSleepTimer() {
        sleepTimerCoordinator.clear()
    }

    fun consumeTrackEndSleepStop(hasNextPart: Boolean): Boolean =
        sleepTimerCoordinator.consumeTrackEndStop(hasNextPart)

    /** 队列跨稿件切歌或歌单起播时，标记下一个打开的视频默认以纯音频听视频进入。 */
    fun requestNextEntryAudioOnly() {
        pendingAudioOnlyEntry = true
    }

    fun consumeNextEntryAudioOnly(): Boolean {
        val pending = pendingAudioOnlyEntry
        pendingAudioOnlyEntry = false
        return pending
    }

    fun hasPendingNextEntryAudioOnly(): Boolean = pendingAudioOnlyEntry

    fun attach(owner: Any, controller: PlaybackController) {
        this.owner = owner
        bind(controller)
        mutableState.update { it.copy(active = true, detached = false, fullscreen = false, handOffRequested = false) }
    }

    private fun bind(controller: PlaybackController) {
        if (this.controller === controller) return
        // 新视频接管时立即停住旧传输，不能仅依赖窗口生命周期或音频焦点。
        this.controller?.pause()
        this.controller = controller
        binding?.cancel()
        val version = ++revision
        mutableState.update { it.copy(playback = controller.state.value) }
        binding = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.state.collect { value ->
                if (version == revision) mutableState.update { it.copy(playback = value) }
            }
        }
    }

    /** true 表示页面仍是前台所有者且不交接，可以清理它注册的动作。 */
    fun detach(owner: Any): Boolean {
        if (this.owner !== owner) return false
        this.owner = null
        if (state.value.detached || state.value.handOffRequested) return false
        if (pendingAudioOnlyEntry) {
            releaseControllerKeepListenSession()
            return true
        }
        clear()
        return true
    }

    /** 跨页面切歌交接期间仅解绑旧控制器，保留进程级定时关闭与列表范围选择。 */
    fun detachControllerOnly(owner: Any): Boolean {
        if (this.owner !== owner) return false
        this.owner = null
        if (state.value.detached || state.value.handOffRequested) return false
        releaseControllerKeepListenSession()
        return true
    }

    private fun releaseControllerKeepListenSession() {
        revision++
        binding?.cancel(); binding = null
        controller = null
        mutableState.update {
            PlaybackSessionState(
                sleepTimer = it.sleepTimer,
                listenListSelection = it.listenListSelection,
            )
        }
    }

    fun setFullscreen(owner: Any, fullscreen: Boolean) {
        if (this.owner === owner) mutableState.update { it.copy(fullscreen = fullscreen) }
    }
    fun requestHandOff() { mutableState.update { it.copy(handOffRequested = true) } }
    fun cancelHandOff() { mutableState.update { it.copy(handOffRequested = false) } }
    /** 旧页面的 onDispose 不能取消新页面刚登记的交接。 */
    fun shouldHandOff(player: PlaybackController): Boolean =
        controller === player && state.value.handOffRequested
    fun cancelHandOff(player: PlaybackController) {
        if (shouldHandOff(player)) cancelHandOff()
    }
    fun adopt(controller: PlaybackController) {
        bind(controller)
        mutableState.update { it.copy(active = true, detached = true, handOffRequested = false) }
    }
    fun updateMetadata(video: VideoItem?, title: String, author: String, cover: String) {
        mutableState.update {
            it.copy(video = video, live = LiveSessionInfo(), title = title, author = author, cover = cover)
        }
    }

    fun updateLiveMetadata(roomId: Long, title: String, author: String, cover: String) {
        mutableState.update {
            // 房间标题/封面刷新不能清掉仅声音标记；换房间由 adoptLive/新的路由入口显式决定。
            it.copy(video = null, live = it.live.copy(roomId = roomId), title = title, author = author, cover = cover)
        }
    }
    fun setLiveAudioOnly(enabled: Boolean) {
        mutableState.update { it.copy(live = it.live.copy(audioOnly = enabled)) }
    }
    fun clear() {
        owner = null
        revision++
        binding?.cancel(); binding = null
        sleepTimerCoordinator.clear()
        controller = null
        mutableState.value = PlaybackSessionState()
    }
}
