package com.aritxonly.bdfun.feature.live.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.LiveDanmakuConnection
import com.aritxonly.bdfun.core.domain.LivePlayback
import com.aritxonly.bdfun.core.domain.resolveLiveFallbackQuality
import com.aritxonly.bdfun.core.model.live.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 保留main的请求顺序、同地址重载和300条窗口；离开页面后拒绝迟到结果。 */
internal class LiveRoomStateHolder(
    private val requestedRoomId: Long, private val fallback: LiveRoomInfo, internal val access: LiveReadAccess,
    private val connection: LiveDanmakuConnection, internal val playback: LivePlayback, scope: CoroutineScope,
    private val currentUid: () -> Long, private val clockMillis: () -> Long = System::currentTimeMillis,
    private val clockNanos: () -> Long = System::nanoTime, private val log: (String) -> Unit = {},
    private val messageFilter: (LiveChatMessage) -> Boolean = { true },
) {
    internal val mutable = MutableStateFlow(LiveRoomState())
    val state = mutable.asStateFlow()
    private val job = SupervisorJob(scope.coroutineContext[Job])
    private val ownScope = CoroutineScope(scope.coroutineContext + job)
    private var closed = false
    private var lastLocalEcho: Pair<String, Long>? = null
    private var transportJob: Job? = null
    internal var lastStartedByHolderUrl: String? = null
    internal var lastVideoStreamUrl: String? = null
    private var followBusy = false
    private var relationKnown = false
    val displayRoom get() = mutable.value.content.room ?: fallback.copy(roomId = requestedRoomId)

    suspend fun loadRoom(initialAudioOnly: Boolean = false) {
        if (initialAudioOnly && !mutable.value.playback.audioOnly) toggleAudioOnly(true)
        val roomId = if (requestedRoomId > 0) requestedRoomId else read { access.liveHotRoomId() } ?: fallback.roomId
        val quality = mutable.value.playback.quality
        val audioOnly = mutable.value.playback.audioOnly
        // 房间信息/清晰度/播放地址并行发起，标题和封面先上屏，流地址随后接。
        kotlinx.coroutines.coroutineScope {
            val infoRequest = async { read { access.liveRoomInfo(roomId) } }
            val qualitiesRequest = async { read { access.liveQualities(roomId) } }
            val urlRequest = async { read { access.livePlayUrl(roomId, quality, audioOnly = audioOnly) } }

            val info = infoRequest.await()
            val portrait = if (info == null) read { access.livePortraitBackground(roomId) } else null
            val room = (info ?: fallback.copy(roomId = roomId)).let {
                if (portrait.isNullOrBlank()) it else it.copy(cover = portrait)
            }
            mutable.update { it.copy(content = it.content.copy(room = room, roomId = room.roomId)) }

            val qualities = qualitiesRequest.await().orEmpty()
            mutable.update { it.copy(content = it.content.copy(qualities = qualities)) }

            val stream = urlRequest.await()
            val url = stream?.url
            if (url != null && !audioOnly) lastVideoStreamUrl = url
            if (audioOnly) playback.setVideoEnabled(false)
            val offline = info != null && !info.live
            mutable.update { current ->
                val oriented = stream?.portrait?.let { vertical ->
                    (current.content.room ?: room).copy(portrait = vertical)
                } ?: (current.content.room ?: room)
                current.copy(
                    content = current.content.copy(room = oriented),
                    playback = current.playback.copy(
                        url = url,
                        roomOffline = offline,
                        error = when {
                            offline && url == null -> "主播当前未开播"
                            url == null -> "直播流拿不到，可能未开播或接口变动"
                            else -> current.playback.error
                        },
                    ),
                )
            }
        }
    }

    suspend fun loadInteraction() = coroutineScope {
        val room = mutable.value.content.room ?: return@coroutineScope
        launch {
            val rows = read { access.history(room.roomId) } ?: return@launch
            mutable.update { state ->
                val known = state.messages.mapTo(HashSet()) { it.id }
                state.copy(messages = (rows.filterNot { it.id in known } + state.messages).takeLast(300))
            }
        }
        if (room.uid <= 0) return@coroutineScope
        launch { audience(false) }
        if (access.isLoggedIn && !followBusy && !relationKnown) launch { refreshRelation(room) }
    }

    suspend fun audience(daily: Boolean): LiveAudience? {
        val room = displayRoom
        if (room.uid <= 0) return null
        val result = read { access.viewers(room.roomId, room.uid, daily) } ?: return null
        if (!daily) mutable.update { it.copy(audience = result) }
        return result
    }

    suspend fun gifts() = read { access.gifts(displayRoom.roomId) }
    suspend fun recommendations() = read { access.recommendations() }?.filter { it.roomId != displayRoom.roomId }

    private suspend fun refreshRelation(room: LiveRoomInfo) {
        if (followBusy) return
        followBusy = true
        try {
            val attribute = read { access.relation(room.uid) } ?: return
            updateFollowing(attribute == 2 || attribute == 6)
        } finally { followBusy = false }
    }

    private fun updateFollowing(enabled: Boolean) {
        relationKnown = true
        mutable.update { it.copy(content = it.content.copy(room = it.content.room?.copy(following = enabled))) }
    }

    suspend fun toggleFollow(): String? {
        if (closed || followBusy) return null
        if (!access.isLoggedIn) return "请先登录"
        val room = displayRoom
        if (room.uid <= 0) return "主播信息暂不可用"
        if (!relationKnown) {
            refreshRelation(room)
            if (!relationKnown) return "获取关注状态失败"
            if (displayRoom.following != room.following) return null
        }
        followBusy = true
        try {
            val enabled = !room.following
            if (read { access.follow(room.uid, enabled) } != true) return "操作失败，请稍后再试"
            updateFollowing(enabled)
            return null
        } finally { followBusy = false }
    }

    suspend fun loadEmotes() {
        val roomId = mutable.value.content.roomId
        if (roomId <= 0) return
        val emotes = read { access.liveEmoticons(roomId) }.orEmpty()
        mutable.update { it.copy(content = it.content.copy(emotes = emotes)) }
    }

    suspend fun receiveDanmaku() {
        val roomId = mutable.value.content.roomId
        if (roomId <= 0 || closed) return
        connection.disconnect()
        val info = read { access.liveDanmuInfo(roomId) }
        if (info == null) { log("danmuInfo=null room=$roomId"); return }
        log("danmuInfo ok room=$roomId hosts=${info.second.size}")
        val uid = currentUid()
        connection.connect(info.second, info.first, roomId, uid)
        log("ws connect urls=${info.second.size} first=${info.second.firstOrNull()} uid=$uid")
        var logged = 0
        connection.collectMessages { packet ->
            if (closed) return@collectMessages
            if (logged < 6) { log("packet op=${packet.operation} len=${packet.body.size}"); logged++ }
            if (packet.operation != LIVE_DANMAKU_MESSAGE_OPERATION) return@collectMessages
            if (!mutable.value.danmakuConnected) mutable.update {
                // 负数 ID 是进入房间时拉到的历史弹幕，不能被第一条实时消息清掉。
                it.copy(messages = it.messages.filter { message -> message.id < 0 || message.kind == LiveChatKind.SUPER_CHAT },
                    danmakuConnected = true)
            }
            access.decode(String(packet.body, Charsets.UTF_8), clockNanos())?.let { message ->
                handleIncomingLiveMessage(message)
            }
        }
    }

    suspend fun loadSuperChats(roomId: Long) {
        if (roomId <= 0 || closed) return
        val items = read { access.superChats(roomId) } ?: return
        if (closed || mutable.value.content.roomId != roomId) return
        mutable.update { state ->
            val known = state.messages.mapTo(HashSet()) { it.id }
            state.copy(messages = (items.filterNot { it.id in known } + state.messages).takeLast(300))
        }
    }

    fun startPlaybackIfNotPrepared(url: String) {
        if (lastStartedByHolderUrl == url) {
            lastStartedByHolderUrl = null
            return
        }
        startPlayback(url)
    }

    fun startPlayback(url: String) {
        if (closed) return
        try { playback.prepare(url); mutable.update { it.copy(playback = it.playback.copy(playing = true)) } }
        catch (cancel: CancellationException) { throw cancel }
        catch (failure: Exception) { playbackFailure(failure) }
    }

    fun reload(quality: Int) {
        if (closed) return
        transportJob?.cancel()
        mutable.update { it.copy(playback = it.playback.copy(error = null)) }
        transportJob = ownScope.launch {
            val roomId = mutable.value.content.roomId
            val prevUrl = mutable.value.playback.url
            val audioOnly = mutable.value.playback.audioOnly
            val (stream, fallbackActive) = if (audioOnly) {
                resolveAudioOnlyStream(roomId, quality, prevUrl)
            } else {
                read { access.livePlayUrl(roomId, quality, audioOnly = false) } to false
            }
            val url = stream?.url
            if (url == null) {
                mutable.update { it.copy(playback = it.playback.copy(error = "直播重载失败，请稍后再试")) }
                return@launch
            }
            if (audioOnly) playback.setVideoEnabled(false) else lastVideoStreamUrl = url
            if (url != prevUrl) lastStartedByHolderUrl = url
            mutable.update { current ->
                val oriented = stream?.portrait?.let { vertical ->
                    current.content.room?.copy(portrait = vertical)
                }
                current.copy(
                    content = if (oriented != null) current.content.copy(room = oriented) else current.content,
                    playback = current.playback.copy(quality = quality, url = url, audioOnlyFallbackActive = fallbackActive),
                )
            }
            startPlayback(url)
            mutable.update { it.copy(messages = emptyList(), danmakuConnected = false,
                playback = it.playback.copy(playing = true, roomOffline = false, reloadTick = it.playback.reloadTick + 1)) }
        }
    }

    fun toggleAudioOnly(enabled: Boolean) {
        if (closed) return
        transportJob?.cancel()
        val roomId = mutable.value.content.roomId
        if (roomId <= 0) {
            playback.setVideoEnabled(!enabled)
            mutable.update { it.copy(playback = it.playback.copy(audioOnly = enabled, audioOnlyFallbackActive = false, error = null)) }
            return
        }
        if (enabled) {
            mutable.update { it.copy(playback = it.playback.copy(audioOnly = true, audioOnlyFallbackActive = false, error = null)) }
            transportJob = ownScope.launch { enableAudioOnly(roomId) }
        } else {
            transportJob = ownScope.launch { disableAudioOnly(roomId) }
        }
    }

    fun appendLocal(text: String) {
        if (closed) return
        val message = LiveChatMessage(clockMillis(), LiveChatKind.DANMAKU, "我", text, nameColor = 0xFF6699L)
        mutable.update { it.copy(messages = (it.messages + message).takeLast(300)) }
    }

    /**
     * 真正发到直播间；成功才回显，失败把服务端原因交给页面 toast。
     * 返回 null 表示成功（或空消息），非空字符串是给用户看的错误。
     */
    suspend fun sendMessage(text: String): String? {
        if (closed) return null
        val value = text.trim()
        if (value.isEmpty()) return null
        if (!access.isLoggedIn) return "请先登录后再发弹幕"
        val roomId = mutable.value.content.roomId
        if (roomId <= 0L) return "直播间还没加载好"
        val result = access.sendDanmaku(roomId, value)
        currentCoroutineContext().ensureActive()
        if (closed) return null
        return when (result) {
            is Outcome.Success -> {
                lastLocalEcho = value to clockMillis()
                appendLocal(value)
                null
            }
            is Outcome.Failure -> result.error.messageOr("发送失败")
        }
    }

    /** 点赞成功保持静默（返回 null），由调用方只在失败时提示。 */
    suspend fun likeRoom(count: Int, onConfirmed: () -> Unit = {}): String? {
        if (closed || count <= 0) return null
        if (!access.isLoggedIn) return "请先登录"
        val room = displayRoom
        if (room.roomId <= 0 || room.uid <= 0) return "直播间还没加载好"
        val result = access.like(room.roomId, room.uid, count)
        currentCoroutineContext().ensureActive()
        if (closed) return null
        return when (result) {
            is Outcome.Success -> {
                mutable.update {
                    val current = it.content.room ?: return@update it
                    it.copy(content = it.content.copy(room = current.copy(likes = current.likes?.plus(count))))
                }
                onConfirmed()
                null
            }
            is Outcome.Failure -> result.error.messageOr("点赞失败")
        }
    }

    fun togglePlaying() {
        if (closed) return
        val next = !mutable.value.playback.playing
        mutable.update { it.copy(playback = it.playback.copy(playing = next)) }
        if (next) playback.play() else playback.pause()
    }
    /** 系统媒体键的播放/暂停：播放器已经执行过，这里只把页面状态对齐。 */
    fun syncPlaying(playing: Boolean) {
        if (closed || mutable.value.playback.playing == playing) return
        mutable.update { it.copy(playback = it.playback.copy(playing = playing)) }
    }
    fun toggleDanmaku() { if (!closed) mutable.update { it.copy(playback = it.playback.copy(danmakuEnabled = !it.playback.danmakuEnabled)) } }
    fun close(releasePlayback: Boolean = true) {
        if (closed) return
        closed = true
        job.cancel()
        connection.disconnect()
        if (releasePlayback) playback.release()
    }
    private fun handleIncomingLiveMessage(message: LiveChatMessage) {
        when (message.statusEvent) {
            LiveRoomStatusEvent.OFFLINE -> {
                playback.pause()
                mutable.update {
                    it.copy(
                        messages = appendLiveMessage(it.messages, message),
                        playback = it.playback.copy(playing = false, roomOffline = true, error = "主播已下播"),
                    )
                }
                return
            }
            LiveRoomStatusEvent.ONLINE -> {
                val wasOffline = mutable.value.playback.roomOffline
                mutable.update {
                    it.copy(
                        messages = appendLiveMessage(it.messages, message),
                        playback = it.playback.copy(roomOffline = false, error = null),
                    )
                }
                if (wasOffline) reload(mutable.value.playback.quality)
                return
            }
            null -> Unit
        }
        val echo = lastLocalEcho
        if (echo != null && message.kind == LiveChatKind.DANMAKU &&
            message.text == echo.first && clockMillis() - echo.second < 5_000L
        ) {
            lastLocalEcho = null
            return
        }
        if (!messageFilter(message)) return
        mutable.update { it.copy(messages = appendLiveMessage(it.messages, message)) }
    }

    private fun playbackFailure(failure: Exception) {
        mutable.update { it.copy(playback = it.playback.copy(error = failure.message ?: "播放失败")) }
    }
    internal suspend fun <T> read(action: suspend () -> Outcome<T>): T? {
        if (closed) throw CancellationException("直播页已关闭")
        val result = action()
        currentCoroutineContext().ensureActive()
        if (closed) throw CancellationException("直播页已关闭")
        return when (result) { is Outcome.Success -> result.value; is Outcome.Failure -> null }
    }
}
