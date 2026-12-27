package com.aritxonly.bdfun.feature.live.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.live.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class LiveRoomStateHolderTest {
    @Test fun replacementAtCapacityKeepsOtherMessagesAndPreviousSnapshot() {
        val original = (1L..300L).map { LiveChatMessage(it, LiveChatKind.DANMAKU) }
        val replacement = original[50].copy(text = "新消息")
        val next = appendLiveMessage(original, replacement)
        assertEquals(original.filterNot { it.id == replacement.id } + replacement, next)
        assertEquals("", original[50].text)
        assertEquals(next.drop(1) + replacement.copy(id = 301), appendLiveMessage(next, replacement.copy(id = 301)))
    }

    private class Source : LiveRepository {
        val calls = mutableListOf<String>()
        var info: LiveRoomInfo? = null
        var history: List<LiveChatMessage> = emptyList()
        var acceptFollow = true
        var likeFailure: AppError? = null
        var attribute = 0
        var url: Outcome<String?> = Outcome.Success("same-stream")
        var qualitiesResult: Outcome<List<Pair<Int, String>>> = Outcome.Success(listOf(80 to "高清"))
        var playUrlByRequest: (suspend (qn: Int, audioOnly: Boolean) -> Outcome<String?>)? = null
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun viewers(roomId: Long, uid: Long, daily: Boolean) =
            Outcome.Success(LiveAudience(emptyList()))
        override suspend fun gifts(roomId: Long) = Outcome.Success(emptyList<LiveGift>())
        override suspend fun history(roomId: Long) = Outcome.Success(history)
        override suspend fun recommendations() = Outcome.Success(emptyList<LiveCard>())
        override suspend fun relation(uid: Long) = Outcome.Success(attribute)
        override suspend fun follow(uid: Long, enabled: Boolean): Outcome<Boolean> {
            if (!acceptFollow) return Outcome.Success(false)
            attribute = if (enabled) 2 else 0
            return Outcome.Success(true)
        }
        override suspend fun hotRoomId(): Outcome<Long?> { calls += "hot"; return Outcome.Success(null) }
        override suspend fun roomInfo(roomId: Long): Outcome<LiveRoomInfo?> {
            calls += "info:$roomId"
            gate?.let { withContext(NonCancellable) { it.await() } }
            return Outcome.Success(info)
        }
        override suspend fun portraitBackground(roomId: Long): Outcome<String?> { calls += "portrait"; return Outcome.Success("portrait") }
        override suspend fun qualities(roomId: Long): Outcome<List<Pair<Int, String>>> { calls += "qualities"; return qualitiesResult }
        override suspend fun emoticons(roomId: Long) = Outcome.Success(emptyMap<String, String>())
        override suspend fun danmuInfo(roomId: Long) = Outcome.Success("token" to listOf("wss://fixture"))
        override suspend fun playUrl(roomId: Long, qn: Int, audioOnly: Boolean): Outcome<LiveStream?> {
            calls += if (audioOnly) "play:$qn:audio" else "play:$qn"
            val stream = playUrlByRequest?.invoke(qn, audioOnly) ?: url
            return when (stream) {
                is Outcome.Success -> Outcome.Success(stream.value?.let { LiveStream(it, portrait = true) })
                is Outcome.Failure -> stream
            }
        }
        override suspend fun superChats(roomId: Long) = Outcome.Success(emptyList<LiveChatMessage>())
        override suspend fun like(roomId: Long, anchorId: Long, count: Int): Outcome<Unit> {
            calls += "like:$roomId:$anchorId"
            return likeFailure?.let { Outcome.Failure(it) } ?: Outcome.Success(Unit)
        }
        override suspend fun sendDanmaku(roomId: Long, text: String): Outcome<Unit> {
            calls += "send:$roomId:$text"
            return Outcome.Success(Unit)
        }
    }
    private class Connection : LiveDanmakuConnection {
        var packets = emptyList<LiveDanmakuPacket>()
        var disconnects = 0
        var uid: Long? = null
        override fun connect(urls: List<String>, token: String, roomId: Long, uid: Long) { this.uid = uid }
        override fun disconnect() { disconnects++ }
        override suspend fun collectMessages(consumer: suspend (LiveDanmakuPacket) -> Unit) { packets.forEach { consumer(it) } }
    }
    private class Playback : LivePlayback {
        val prepared = mutableListOf<String>()
        val videoEnabledCalls = mutableListOf<Boolean>()
        var releases = 0
        var fail = false
        override fun prepare(url: String) { prepared += url; if (fail) error("decoder") }
        override fun play() {}
        override fun pause() {}
        override fun release() { releases++ }
        override fun setVideoEnabled(enabled: Boolean) { videoEnabledCalls += enabled }
    }
    private class Fixture(
        id: Long = 0,
        messageFilter: (LiveChatMessage) -> Boolean = { true },
        fallback: LiveRoomInfo = LiveRoomInfo(42, "标题", "主播", 7),
        decoder: LiveMessageDecoder = LiveMessageDecoder { raw, n ->
            if (raw == "unsupported") null else LiveChatMessage(n, LiveChatKind.DANMAKU, "观众", raw)
        },
    ) : AutoCloseable {
        val source = Source()
        val connection = Connection()
        val playback = Playback()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        private var sequence = 0L
        val holder = LiveRoomStateHolder(
            id,
            fallback,
            LiveReadAccess(source, LoginStatus { true }, decoder),
            connection,
            playback,
            scope,
            { 7 },
            { ++sequence },
            { ++sequence },
            messageFilter = messageFilter,
        )
        override fun close() { holder.close(); scope.cancel() }
    }

    @Test fun missingHotAndInfoKeepMainFallbackAndRequestOrder() = runBlocking {
        Fixture().use { f ->
            f.holder.loadRoom()
            // 四个请求现在并行发起，只保证都请求过，不保证串行顺序。
            assertEquals(
                setOf("hot", "info:42", "portrait", "qualities", "play:10000"),
                f.source.calls.toSet(),
            )
            assertEquals(42L, f.holder.displayRoom.roomId)
            assertEquals("portrait", f.holder.displayRoom.cover)
            assertEquals("same-stream", f.holder.state.value.playback.url)
        }
    }
    @Test fun sameUrlReloadStillPreparesAndClearsMessagesEvenWhenPreparationFails() = runBlocking {
        Fixture(9).use { f ->
            f.holder.loadRoom(); f.holder.appendLocal("本地")
            f.playback.fail = true
            f.holder.reload(80)
            assertEquals(listOf("same-stream"), f.playback.prepared)
            assertEquals(80, f.holder.state.value.playback.quality)
            assertEquals(1, f.holder.state.value.playback.reloadTick)
            assertTrue(f.holder.state.value.messages.isEmpty())
            assertTrue(f.holder.state.value.playback.playing)
            assertEquals("decoder", f.holder.state.value.playback.error)
        }
    }
    @Test fun failedReloadKeepsExistingStreamQualityAndMessages() = runBlocking {
        Fixture(9).use { f ->
            f.holder.loadRoom(); f.holder.appendLocal("保留")
            f.source.url = Outcome.Failure(AppError.Network("offline"))
            f.holder.reload(80)
            val state = f.holder.state.value
            assertEquals("same-stream", state.playback.url)
            assertEquals(10000, state.playback.quality)
            assertEquals(listOf("保留"), state.messages.map { it.text })
            assertEquals(0, state.playback.reloadTick)
            assertEquals("直播重载失败，请稍后再试", state.playback.error)
        }
    }
    @Test fun firstBusinessPacketClearsLocalEchoEvenWhenDecoderDoesNotSupportIt() = runBlocking {
        Fixture(9).use { f ->
            f.holder.loadRoom(); f.holder.appendLocal("本地")
            f.connection.packets = listOf(LiveDanmakuPacket(1, 3, 1, byteArrayOf()),
                LiveDanmakuPacket(1, 5, 2, "unsupported".toByteArray()))
            f.holder.receiveDanmaku()
            assertTrue(f.holder.state.value.danmakuConnected)
            assertTrue(f.holder.state.value.messages.isEmpty())
            assertEquals(7L, f.connection.uid)
            f.connection.packets = (1..305).map { LiveDanmakuPacket(1, 5, it, "$it".toByteArray()) }
            f.holder.receiveDanmaku()
            assertEquals(300, f.holder.state.value.messages.size)
            assertEquals("6", f.holder.state.value.messages.first().text)
        }
    }
    @Test fun closeRejectsLateResponseAndReleasesExactlyOnce() = runBlocking {
        Fixture(9).use { f ->
            f.source.gate = CompletableDeferred()
            val request = launch(Dispatchers.Unconfined) { f.holder.loadRoom() }
            f.holder.close(); f.holder.close()
            f.source.gate!!.complete(Unit); request.join()
            // 并行后关闭前四路请求都可能已经发出；关键是关闭后不再落地任何房间状态。
            assertTrue(f.source.calls.contains("info:9"))
            assertTrue(f.source.calls.size <= 4)
            assertNull(f.holder.state.value.content.room)
            assertEquals(1, f.playback.releases)
            assertEquals(1, f.connection.disconnects)
        }
    }
    @Test fun likeReportsSelectedRoomAndAnchor() = runBlocking {
        Fixture(9).use { f ->
            f.source.info = LiveRoomInfo(9, "标题", "主播", 7, likes = 15)
            f.holder.loadRoom()
            var confirmed = false
            assertNull(f.holder.likeRoom(3) { confirmed = true })
            assertTrue(f.source.calls.contains("like:9:7"))
            assertTrue(confirmed)
            assertEquals(18L, f.holder.displayRoom.likes)
        }
    }

    @Test fun failedLikeReportsErrorWithoutConfirmingOrCounting() = runBlocking {
        Fixture(9).use { f ->
            f.source.info = LiveRoomInfo(9, "标题", "主播", 7, likes = 15)
            f.holder.loadRoom()
            f.source.likeFailure = AppError.Network("offline")
            var confirmed = false
            assertEquals("offline", f.holder.likeRoom(2) { confirmed = true })
            assertFalse(confirmed)
            assertEquals(15L, f.holder.displayRoom.likes)
        }
    }

    @Test fun loadRoomRequestsOnlyAudioStreamWhenAudioOnlyWasEnabledBeforeLoad() = runBlocking {
        Fixture(9).use { f ->
            f.holder.loadRoom(initialAudioOnly = true)
            assertTrue(f.source.calls.contains("play:10000:audio"))
            assertFalse(f.source.calls.contains("play:10000"))
            assertTrue(f.holder.state.value.playback.audioOnly)
            assertEquals(false, f.playback.videoEnabledCalls.last())
        }
    }

    @Test fun loadInteractionLoadsHistoryAndKeepsItAfterFirstLivePacket() = runBlocking {
        Fixture(9).use { f ->
            f.source.info = LiveRoomInfo(9, "标题", "主播", 7)
            f.source.history = listOf(LiveChatMessage(-1, LiveChatKind.DANMAKU, "观众", "历史消息"))
            f.holder.loadRoom()
            f.holder.loadInteraction()
            assertEquals(listOf("历史消息"), f.holder.state.value.messages.map { it.text })
            f.connection.packets = listOf(LiveDanmakuPacket(1, 5, 2, "live".toByteArray()))
            f.holder.receiveDanmaku()
            assertEquals(listOf("历史消息", "live"), f.holder.state.value.messages.map { it.text })
        }
    }

    @Test fun likeWithoutAnchorUidIsRejectedBeforeRequest() = runBlocking {
        Fixture(9, fallback = LiveRoomInfo(9, "直播间", "", 0L)).use { f ->
            f.holder.loadRoom()
            assertEquals("直播间还没加载好", f.holder.likeRoom(1))
            assertFalse(f.source.calls.any { it.startsWith("like:") })
        }
    }

    @Test fun toggleFollowUsesConfirmedRelation() = runBlocking {
        Fixture(9).use { f ->
            f.source.info = LiveRoomInfo(9, "标题", "主播", 7)
            f.holder.loadRoom()
            f.holder.loadInteraction()
            assertFalse(f.holder.displayRoom.following)
            assertNull(f.holder.toggleFollow())
            assertEquals(2, f.source.attribute)
            assertTrue(f.holder.displayRoom.following)
            assertNull(f.holder.toggleFollow())
            assertFalse(f.holder.displayRoom.following)
        }
    }

    @Test fun toggleAudioOnlyPrefersOnlyAudioStreamAndDisablesVideo() = runBlocking {
        Fixture(9).use { f ->
            f.source.playUrlByRequest = { _, audioOnly ->
                if (audioOnly) Outcome.Success("audio-only-stream") else Outcome.Success("video-stream")
            }
            f.holder.loadRoom()
            f.holder.toggleAudioOnly(true)
            val playback = f.holder.state.value.playback
            assertTrue(playback.audioOnly)
            assertFalse(playback.audioOnlyFallbackActive)
            assertEquals("audio-only-stream", playback.url)
            assertTrue(f.source.calls.contains("play:10000:audio"))
            assertEquals(listOf("audio-only-stream"), f.playback.prepared)
            assertEquals(listOf(false), f.playback.videoEnabledCalls)
        }
    }

    @Test fun toggleAudioOnlyFallsBackToLowestQualityAndDisablesVideoWhenOnlyAudioUnavailable() = runBlocking {
        Fixture(9).use { f ->
            f.source.qualitiesResult = Outcome.Success(listOf(10000 to "原画", 150 to "超清", 80 to "流畅"))
            f.source.playUrlByRequest = { qn, audioOnly ->
                when {
                    audioOnly -> Outcome.Success(null)
                    qn == 80 -> Outcome.Success("low-quality-stream")
                    else -> Outcome.Success("high-quality-stream")
                }
            }
            f.holder.loadRoom()
            f.holder.toggleAudioOnly(true)
            val playback = f.holder.state.value.playback
            assertTrue(playback.audioOnly)
            assertTrue(playback.audioOnlyFallbackActive)
            assertEquals(10000, playback.quality)
            assertEquals("low-quality-stream", playback.url)
            assertTrue(f.source.calls.contains("play:10000:audio"))
            assertTrue(f.source.calls.contains("play:80"))
            assertEquals(listOf("low-quality-stream"), f.playback.prepared)
            assertEquals(listOf(false), f.playback.videoEnabledCalls)
        }
    }

    @Test fun toggleAudioOnlyFallsBackWhenOnlyAudioReturnsSameHighQualityUrl() = runBlocking {
        Fixture(9).use { f ->
            f.source.qualitiesResult = Outcome.Success(listOf(10000 to "原画", 80 to "流畅"))
            f.source.playUrlByRequest = { qn, _ ->
                if (qn == 80) Outcome.Success("low-quality-stream") else Outcome.Success("high-quality-stream")
            }
            f.holder.loadRoom()
            f.holder.toggleAudioOnly(true)
            val playback = f.holder.state.value.playback
            assertTrue(playback.audioOnly)
            assertTrue(playback.audioOnlyFallbackActive)
            assertEquals("low-quality-stream", playback.url)
            assertEquals(listOf(false), f.playback.videoEnabledCalls)
        }
    }

    @Test fun toggleAudioOnlyOffRestoresOriginalQualityAndEnablesVideo() = runBlocking {
        Fixture(9).use { f ->
            f.source.playUrlByRequest = { _, audioOnly ->
                if (audioOnly) Outcome.Success("audio-only-stream") else Outcome.Success("video-stream")
            }
            f.holder.loadRoom()
            f.holder.toggleAudioOnly(true)
            f.holder.toggleAudioOnly(false)
            val playback = f.holder.state.value.playback
            assertFalse(playback.audioOnly)
            assertFalse(playback.audioOnlyFallbackActive)
            assertEquals("video-stream", playback.url)
            assertEquals(listOf("audio-only-stream", "video-stream"), f.playback.prepared)
            assertEquals(listOf(false, true), f.playback.videoEnabledCalls)
        }
    }

    @Test fun reloadInAudioOnlyFallbackModeReusesFallbackAndDisablesVideo() = runBlocking {
        Fixture(9).use { f ->
            f.source.qualitiesResult = Outcome.Success(listOf(10000 to "原画", 150 to "超清", 80 to "流畅"))
            f.source.playUrlByRequest = { qn, audioOnly ->
                when {
                    audioOnly -> Outcome.Success(null)
                    qn == 80 -> Outcome.Success("low-quality-stream")
                    else -> Outcome.Success("high-quality-$qn")
                }
            }
            f.holder.loadRoom()
            f.holder.toggleAudioOnly(true)
            f.playback.prepared.clear()
            f.holder.reload(150)
            val playback = f.holder.state.value.playback
            assertTrue(playback.audioOnly)
            assertTrue(playback.audioOnlyFallbackActive)
            assertEquals(150, playback.quality)
            assertEquals("low-quality-stream", playback.url)
            assertEquals(listOf("low-quality-stream"), f.playback.prepared)
            assertEquals(false, f.playback.videoEnabledCalls.last())
        }
    }

    @Test fun toggleAudioOnlyCancelsInflightReloadAndPreventsStaleUrlOverwrite() = runBlocking {
        Fixture(9).use { f ->
            f.holder.loadRoom()
            val reloadGate = CompletableDeferred<Unit>()
            f.source.playUrlByRequest = { qn, audioOnly ->
                if (!audioOnly && qn == 80) {
                    reloadGate.await()
                    Outcome.Success("stale-reload-stream")
                } else if (audioOnly) {
                    Outcome.Success("audio-only-stream")
                } else {
                    Outcome.Success("video-stream")
                }
            }
            f.holder.reload(80)
            f.holder.toggleAudioOnly(true)
            reloadGate.complete(Unit)
            val playback = f.holder.state.value.playback
            assertTrue(playback.audioOnly)
            assertEquals("audio-only-stream", playback.url)
            assertEquals(listOf("audio-only-stream"), f.playback.prepared)
        }
    }

    @Test fun disableAudioOnlyFromTrueAudioStreamKeepsAudioOnlyAndSetsErrorWhenRestoreFails() = runBlocking {
        Fixture(9).use { f ->
            f.source.playUrlByRequest = { _, audioOnly ->
                if (audioOnly) Outcome.Success("audio-only-stream") else Outcome.Success("video-stream")
            }
            f.holder.loadRoom()
            f.holder.toggleAudioOnly(true)
            f.source.playUrlByRequest = { _, _ -> Outcome.Success(null) }
            f.holder.toggleAudioOnly(false)
            val playback = f.holder.state.value.playback
            assertTrue(playback.audioOnly)
            assertEquals("audio-only-stream", playback.url)
            assertEquals("恢复视频流失败，请稍后再试", playback.error)
            assertEquals(listOf(false), f.playback.videoEnabledCalls)
        }
    }

    @Test fun closeWithReleaseFalseDisconnectsChatWithoutReleasingPlayer() = runBlocking {
        Fixture(9).use { f ->
            f.holder.loadRoom()
            f.holder.close(releasePlayback = false)
            assertEquals(1, f.connection.disconnects)
            assertEquals(0, f.playback.releases)
        }
    }

    @Test fun messageFilterSuppressesBlockedMessagesWhenConfigured() = runBlocking {
        val enterMsg = LiveChatMessage(1, LiveChatKind.SYSTEM, "", "张三 进入直播间")
        val chatMsg = LiveChatMessage(2, LiveChatKind.DANMAKU, "李四", "大家好")
        Fixture(
            id = 9,
            messageFilter = { !it.text.endsWith("进入直播间") },
            decoder = LiveMessageDecoder { raw, _ -> if (raw == "enter") enterMsg else chatMsg },
        ).use { f ->
            f.holder.loadRoom()
            f.connection.packets = listOf(
                LiveDanmakuPacket(1, 5, 1, "enter".toByteArray()),
                LiveDanmakuPacket(1, 5, 2, "chat".toByteArray()),
            )
            f.holder.receiveDanmaku()
            assertEquals(listOf("大家好"), f.holder.state.value.messages.map { it.text })
        }
    }

    @Test fun preparingAndLivePacketsToggleRoomOfflineState() = runBlocking {
        Fixture(
            id = 9,
            decoder = LiveMessageDecoder { raw, n ->
                when (raw) {
                    "offline" -> LiveChatMessage(n, LiveChatKind.SYSTEM, "", "主播已下播", meta = LiveChatMeta(statusEvent = LiveRoomStatusEvent.OFFLINE))
                    "online" -> LiveChatMessage(n, LiveChatKind.SYSTEM, "", "主播开播了", meta = LiveChatMeta(statusEvent = LiveRoomStatusEvent.ONLINE))
                    else -> null
                }
            },
        ).use { f ->
            f.holder.loadRoom()
            f.connection.packets = listOf(LiveDanmakuPacket(1, 5, 1, "offline".toByteArray()))
            f.holder.receiveDanmaku()
            assertTrue(f.holder.state.value.playback.roomOffline)
            assertFalse(f.holder.state.value.playback.playing)
            assertEquals("主播已下播", f.holder.state.value.playback.error)

            f.connection.packets = listOf(LiveDanmakuPacket(1, 5, 2, "online".toByteArray()))
            f.holder.receiveDanmaku()
            assertFalse(f.holder.state.value.playback.roomOffline)
            assertTrue(f.holder.state.value.playback.playing)
            assertNull(f.holder.state.value.playback.error)
        }
    }
}
