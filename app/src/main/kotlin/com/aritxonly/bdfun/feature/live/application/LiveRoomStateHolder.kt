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

internal data class LiveRoomContentState(
    val room: LiveRoomInfo? = null, val roomId: Long = 0,
    val qualities: List<Pair<Int, String>> = emptyList(), val emotes: Map<String, String> = emptyMap(),
)
internal data class LiveTransportState(
    val url: String? = null, val error: String? = null, val quality: Int = 10000,
    val playing: Boolean = true, val danmakuEnabled: Boolean = true, val reloadTick: Int = 0,
    val audioOnly: Boolean = false, val audioOnlyFallbackActive: Boolean = false,
    val roomOffline: Boolean = false,
)
internal data class LiveRoomState(
    val content: LiveRoomContentState = LiveRoomContentState(), val playback: LiveTransportState = LiveTransportState(),
    val messages: List<LiveChatMessage> = emptyList(), val danmakuConnected: Boolean = false,
)

/** 一次分配生成新窗口，不修改已发布的列表。重复 ID 以最新一条为准。 */
internal fun appendLiveMessage(history: List<LiveChatMessage>, message: LiveChatMessage): List<LiveChatMessage> {
    val next = ArrayList<LiveChatMessage>(minOf(300, history.size + 1))
    for (old in history) if (old.id != message.id) next.add(old)
    if (next.size >= 300) next.subList(0, next.size - 299).clear()
    next.add(message)
    return next
}

/** 保留main的请求顺序、同地址重载和300条窗口；离开页面后拒绝迟到结果。 */
internal class LiveRoomStateHolder(
    private val requestedRoomId: Long, private val fallback: LiveRoomInfo, private val access: LiveReadAccess,
    private val connection: LiveDanmakuConnection, private val playback: LivePlayback, scope: CoroutineScope,
    private val currentUid: () -> Long, private val clockMillis: () -> Long = System::currentTimeMillis,
    private val clockNanos: () -> Long = System::nanoTime, private val log: (String) -> Unit = {},
    private val messageFilter: (LiveChatMessage) -> Boolean = { true },
) {
    private val mutable = MutableStateFlow(LiveRoomState())
    val state = mutable.asStateFlow()
    private val job = SupervisorJob(scope.coroutineContext[Job])
    private val ownScope = CoroutineScope(scope.coroutineContext + job)
    private var closed = false
    private var lastLocalEcho: Pair<String, Long>? = null
    private var transportJob: Job? = null
    private var lastStartedByHolderUrl: String? = null
    private var lastVideoStreamUrl: String? = null
    val displayRoom get() = mutable.value.content.room ?: fallback.copy(roomId = requestedRoomId)

    suspend fun loadRoom() {
        val roomId = if (requestedRoomId > 0) requestedRoomId else read { access.liveHotRoomId() } ?: fallback.roomId
        val quality = mutable.value.playback.quality
        // 房间信息/背景/清晰度/播放地址互不依赖，四条并行；标题和封面先上屏，流地址随后接。
        kotlinx.coroutines.coroutineScope {
            val infoRequest = async { read { access.liveRoomInfo(roomId) } }
            val portraitRequest = async { read { access.livePortraitBackground(roomId) } }
            val qualitiesRequest = async { read { access.liveQualities(roomId) } }
            val urlRequest = async { read { access.livePlayUrl(roomId, quality) } }

            val info = infoRequest.await()
            val portrait = portraitRequest.await()
            val room = (info ?: fallback.copy(roomId = roomId)).let {
                if (portrait.isNullOrBlank()) it else it.copy(cover = portrait)
            }
            mutable.update { it.copy(content = it.content.copy(room = room, roomId = roomId)) }

            val qualities = qualitiesRequest.await().orEmpty()
            mutable.update { it.copy(content = it.content.copy(qualities = qualities)) }

            val url = urlRequest.await()
            if (url != null) lastVideoStreamUrl = url
            val offline = info != null && !info.live
            mutable.update {
                it.copy(
                    playback = it.playback.copy(
                        url = url,
                        roomOffline = offline,
                        error = when {
                            offline && url == null -> "主播当前未开播"
                            url == null -> "直播流拿不到，可能未开播或接口变动"
                            else -> it.playback.error
                        },
                    ),
                )
            }
        }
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
            if (!mutable.value.danmakuConnected) mutable.update { it.copy(messages = it.messages.filter { message -> message.kind == LiveChatKind.SUPER_CHAT }, danmakuConnected = true) }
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
            val (url, fallbackActive) = if (audioOnly) {
                resolveAudioOnlyStream(roomId, quality, prevUrl)
            } else {
                read { access.livePlayUrl(roomId, quality, audioOnly = false) } to false
            }
            if (url == null) {
                mutable.update { it.copy(playback = it.playback.copy(error = "直播重载失败，请稍后再试")) }
                return@launch
            }
            if (audioOnly) playback.setVideoEnabled(false) else lastVideoStreamUrl = url
            if (url != prevUrl) lastStartedByHolderUrl = url
            mutable.update {
                it.copy(playback = it.playback.copy(quality = quality, url = url, audioOnlyFallbackActive = fallbackActive))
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

    private suspend fun resolveAudioOnlyStream(
        roomId: Long,
        quality: Int,
        prevUrl: String?,
    ): Pair<String?, Boolean> {
        val audioUrl = read { access.livePlayUrl(roomId, quality, audioOnly = true) }?.takeIf { it.isNotBlank() }
        val videoBaseline = lastVideoStreamUrl ?: prevUrl
        if (audioUrl != null && audioUrl != videoBaseline) return audioUrl to false
        val fallbackQn = resolveLiveFallbackQuality(mutable.value.content.qualities)
        val fallbackUrl = if (fallbackQn != null && fallbackQn != quality) {
            read { access.livePlayUrl(roomId, fallbackQn, audioOnly = false) }?.takeIf { it.isNotBlank() }
        } else null
        return (fallbackUrl ?: audioUrl) to true
    }

    private suspend fun enableAudioOnly(roomId: Long) {
        val currentQuality = mutable.value.playback.quality
        val prevUrl = mutable.value.playback.url
        val (nextUrl, fallbackActive) = resolveAudioOnlyStream(roomId, currentQuality, prevUrl)
        if (!mutable.value.playback.audioOnly) return
        playback.setVideoEnabled(false)
        mutable.update {
            it.copy(
                playback = it.playback.copy(
                    url = nextUrl ?: it.playback.url,
                    audioOnlyFallbackActive = fallbackActive,
                    error = if (nextUrl == null && prevUrl == null) "直播仅播声音切换失败，请稍后再试" else null,
                ),
            )
        }
        if (nextUrl != null && nextUrl != prevUrl) {
            lastStartedByHolderUrl = nextUrl
            startPlayback(nextUrl)
        }
    }

    private suspend fun disableAudioOnly(roomId: Long) {
        val currentQuality = mutable.value.playback.quality
        val prevUrl = mutable.value.playback.url
        val wasFallback = mutable.value.playback.audioOnlyFallbackActive
        val restoredUrl = read { access.livePlayUrl(roomId, currentQuality, audioOnly = false) }?.takeIf { it.isNotBlank() }
        if (restoredUrl == null) {
            if (!wasFallback) {
                mutable.update { it.copy(playback = it.playback.copy(error = "恢复视频流失败，请稍后再试")) }
            } else {
                playback.setVideoEnabled(true)
                mutable.update {
                    it.copy(playback = it.playback.copy(audioOnly = false, audioOnlyFallbackActive = false, error = "恢复原画质失败，已保持当前画面"))
                }
            }
            return
        }
        lastVideoStreamUrl = restoredUrl
        playback.setVideoEnabled(true)
        if (restoredUrl != prevUrl) lastStartedByHolderUrl = restoredUrl
        mutable.update {
            it.copy(playback = it.playback.copy(url = restoredUrl, audioOnly = false, audioOnlyFallbackActive = false, error = null))
        }
        if (restoredUrl != prevUrl) startPlayback(restoredUrl)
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
    suspend fun likeRoom(count: Int): String {
        if (!access.isLoggedIn) return "请先登录"
        val room = displayRoom
        if (room.roomId <= 0) return "直播间还没加载好"
        return when (val result = access.like(room.roomId, room.uid, count)) {
            is Outcome.Success -> "点赞成功"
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
    private suspend fun <T> read(action: suspend () -> Outcome<T>): T? {
        if (closed) throw CancellationException("直播页已关闭")
        val result = action()
        currentCoroutineContext().ensureActive()
        if (closed) throw CancellationException("直播页已关闭")
        return when (result) { is Outcome.Success -> result.value; is Outcome.Failure -> null }
    }
}
