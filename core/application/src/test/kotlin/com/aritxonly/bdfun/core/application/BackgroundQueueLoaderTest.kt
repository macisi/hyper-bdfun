package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.model.video.VideoDetailOwner

import com.aritxonly.bdfun.core.model.video.VideoDetailInfo

import com.aritxonly.bdfun.core.model.video.VideoDetailCounts

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class BackgroundQueueLoaderTest {
    private val detail = VideoDetail(
        bvid = "one",
        aid = 42,
        title = "标题",
        cover = "",
        desc = "简介",
        owner = VideoDetailOwner(
            ownerName = "UP",
            ownerFace = "",
            ownerMid = 7,
            ownerSign = "",
        ),
        counts = VideoDetailCounts(
            play = 0,
            danmaku = 0,
            like = 10,
            coin = 3,
            favorite = 4,
            share = 0,
            reply = 0,
        ),
        info = VideoDetailInfo(
            pubdate = 0,
            duration = 10,
            cid = 12,
            tname = "分区",
            pages = listOf(VideoPage(12, 1, "一", 10), VideoPage(13, 2, "二", 20)),
        ),
    )
    private class Videos : VideoRepository {
        override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> = Outcome.Success(
            VideoDetail(
                bvid = bvid,
                aid = 100L,
                title = "标题-$bvid",
                cover = "",
                desc = "",
                owner = VideoDetailOwner("UP", "", 7, ""),
                counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
                info = VideoDetailInfo(0, 30, cid = 999L, tname = "", pages = listOf(VideoPage(999L, 1, "P1", 30))),
            )
        )
        override suspend fun related(bvid: String): Outcome<List<VideoItem>> = error("unused")
    }
    private class Streams : VideoPlaybackRepository {
        var gate: CompletableDeferred<Unit>? = null
        val requests = mutableListOf<VideoStreamRequest>()
        override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> {
            requests += request; gate?.await()
            return Outcome.Success(PlayInfo(emptyList(), "audio", "fallback", 20000, emptyList()))
        }
        override suspend fun danmaku(cid: Long, durationSec: Int): Outcome<List<DanmakuItem>> = error("unused")
        override suspend fun resumePosition(detail: VideoDetail): Outcome<Long> = error("unused")
    }
    @Test fun nextPageUsesCurrentPreferencesAndAudioTrack() = runBlocking {
        val streams = Streams()
        val track = BackgroundQueueLoader(Videos(), streams).skip(detail, 12, 1, 64, "hevc", "base")!!
        assertEquals(13L, track.cid)
        assertEquals("audio", track.audioUrl)
        assertEquals(20, streams.requests.single().durationSec)
        assertEquals(64, streams.requests.single().quality)
        assertEquals("hevc", streams.requests.single().codecPreference)
    }
    @Test fun edgeOfQueueDoesNotRequestAnotherStream() = runBlocking {
        val streams = Streams()
        assertNull(BackgroundQueueLoader(Videos(), streams).skip(detail, 13, 1, 80, "auto", "base"))
        assertTrue(streams.requests.isEmpty())
    }
    @Test fun exitingInvalidatesPendingSelection() = runBlocking {
        val streams = Streams().apply { gate = CompletableDeferred() }
        val loader = BackgroundQueueLoader(Videos(), streams)
        val result = async(start = CoroutineStart.UNDISPATCHED) { loader.skip(detail, 12, 1, 80, "auto", "base") }
        loader.invalidate(); streams.gate!!.complete(Unit)
        assertNull(result.await())
    }
    @Test fun cancellationIsNotConvertedIntoMissingTrack() = runBlocking {
        val streams = Streams().apply { gate = CompletableDeferred() }
        val loader = BackgroundQueueLoader(Videos(), streams)
        val result = async(start = CoroutineStart.UNDISPATCHED) { loader.skip(detail, 12, 1, 80, "auto", "base") }
        result.cancelAndJoin()
        assertTrue(result.isCancelled)
    }

    @Test fun crossVideoQueueFallbackPreloadAndSelectQueueIndexWork() = runBlocking {
        val queue = PlaybackQueueStateHolder()
        val items = listOf(
            VideoItem("one", 1, "一", "", "", "", 0, 0, 0, 0, 0),
            VideoItem("two", 2, "二", "", "", "", 0, 0, 0, 0, 0),
            VideoItem("three", 3, "三", "", "", "", 0, 0, 0, 0, 0),
        )
        queue.set(items, "one")
        val singlePartDetail = detail.copy(
            info = detail.info.copy(pages = listOf(VideoPage(12, 1, "一", 10))),
        )
        val loader = BackgroundQueueLoader(Videos(), Streams(), queue)

        // preloadNextAudioTrack 是只读预解析，不改变当前队列下标
        val preloaded = loader.preloadNextAudioTrack(singlePartDetail, 12, 64, "auto", "base")
        assertNotNull(preloaded)
        assertEquals("two", preloaded!!.detail.bvid)
        assertEquals(0, queue.state.value.index)

        // skip 回退到跨稿件队列并推进游标
        val skipped = loader.skip(singlePartDetail, 12, delta = 1, quality = 64, codec = "auto", cdn = "base")
        assertNotNull(skipped)
        assertEquals("two", skipped!!.detail.bvid)
        assertEquals(1, queue.state.value.index)

        // selectQueueIndex 支持系统媒体中心点选任意队尾曲目直达切歌
        val selected = loader.selectQueueIndex(singlePartDetail, 12, queueIndex = 2, quality = 64, codec = "auto", cdn = "base")
        assertNotNull(selected)
        assertEquals("three", selected!!.detail.bvid)
        assertEquals(2, queue.state.value.index)
    }

    @Test fun failedQueueLoadKeepsOriginalCursorAndKeyCheckRejectsStaleTarget() = runBlocking {
        val queue = PlaybackQueueStateHolder()
        val items = listOf(
            VideoItem("one", 1, "一", "", "", "", 0, 0, 0, 0, 0),
            VideoItem("two", 2, "二", "", "", "", 0, 0, 0, 0, 0),
        )
        queue.set(items, "one")
        val failingStreams = object : VideoPlaybackRepository {
            override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> =
                Outcome.Failure(AppError.Network("timeout"))
            override suspend fun danmaku(cid: Long, durationSec: Int): Outcome<List<DanmakuItem>> = error("unused")
            override suspend fun resumePosition(detail: VideoDetail): Outcome<Long> = error("unused")
        }
        val singlePart = detail.copy(info = detail.info.copy(pages = listOf(VideoPage(12, 1, "一", 10))))
        val loader = BackgroundQueueLoader(Videos(), failingStreams, queue)
        assertNull(loader.skip(singlePart, 12, delta = 1, quality = 64, codec = "auto", cdn = "base"))
        assertEquals(0, queue.state.value.index)

        // expectedTrackKey 不命中时仍按当前 live items 匹配稳定键，找不到则返回 null 不误跳
        val okLoader = BackgroundQueueLoader(Videos(), Streams(), queue)
        assertNull(okLoader.selectQueueIndex(
            singlePart, 12, queueIndex = 1,
            expectedTrackKey = ListenTrackKey("deleted", 999L),
            ctx = BackgroundLoadContext(64, "auto", "base", audioOnly = true),
        ))
        assertEquals(0, queue.state.value.index)
    }

    @Test fun samePartInheritsManualQualityAndNextBvidReadsNetworkDefault() = runBlocking {
        val second = VideoItem("two", 2, "二", "", "", "", 0, 0, 0, 0, 0)
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(VideoItem("one", 1, "一", "", "", "", 0, 0, 0, 0, 0), second), "one")
        val streams = Streams()
        var defaultReads = 0
        val loader = BackgroundQueueLoader(Videos(), streams, queue) {
            defaultReads++
            0
        }

        val same = loader.skip(detail, 12, 1, 120, "auto", "base")!!
        assertEquals(120, same.requestedQuality)
        assertEquals(0, defaultReads)

        val next = loader.skip(detail, 13, 1, 120, "auto", "base")!!
        assertEquals("two", next.detail.bvid)
        assertEquals(0, next.requestedQuality)
        assertEquals(1, defaultReads)
        assertEquals(listOf(120, 0), streams.requests.map { it.quality })
    }
}
