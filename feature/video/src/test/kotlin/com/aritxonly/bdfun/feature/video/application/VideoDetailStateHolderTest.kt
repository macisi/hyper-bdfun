package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.model.video.VideoDetailOwner

import com.aritxonly.bdfun.core.model.video.VideoDetailInfo

import com.aritxonly.bdfun.core.model.video.VideoDetailCounts

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class VideoDetailStateHolderTest {
    private val video = VideoItem("one", 42, "one", "", "UP", "", 7, 0, 0, 0, 0)
    private val playback = object : VideoPlaybackRepository {
        override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> = Outcome.Failure(AppError.Network("offline"))
        override suspend fun danmaku(cid: Long, durationSec: Int): Outcome<List<DanmakuItem>> = Outcome.Success(emptyList())
        override suspend fun resumePosition(detail: VideoDetail): Outcome<Long> = Outcome.Success(0L)
    }
    private fun holder(repository: VideoRepository, related: List<VideoItem> = emptyList()) =
        VideoDetailStateHolder(repository, related, playback)
    private class Fake : VideoRepository {
        var relatedResult: Outcome<List<VideoItem>> = Outcome.Success(emptyList())
        var detailResult: Outcome<VideoDetail> = Outcome.Failure(AppError.Network("offline"))
        var pgcResult: Outcome<VideoDetail> = Outcome.Failure(AppError.Network("offline"))
        var cancel = false
        val requests = mutableListOf<String>()
        val pgcRequests = mutableListOf<Pair<Long, Long>>()
        override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> {
            requests += bvid
            if (cancel) throw CancellationException()
            return detailResult
        }
        override suspend fun related(bvid: String): Outcome<List<VideoItem>> {
            requests += bvid
            if (cancel) throw CancellationException()
            return relatedResult
        }
        override suspend fun pgcEpisode(epId: Long, seasonId: Long): Outcome<VideoDetail> {
            pgcRequests += epId to seasonId
            if (cancel) throw CancellationException()
            return pgcResult
        }
    }

    @Test fun cachedRecommendationsAreAvailableBeforeNetwork() {
        val items = mutableListOf(video)
        val holder = holder(Fake(), items)
        items.clear()
        assertEquals(listOf(video), holder.state.value.related)
    }

    @Test fun failedRefreshDoesNotEraseCachedRecommendations() = runBlocking {
        val repository = Fake().apply { relatedResult = Outcome.Failure(AppError.Network("offline")) }
        val holder = holder(repository, listOf(video))
        assertTrue(holder.fetchRelated("one").isEmpty())
        assertEquals(listOf(video), holder.state.value.related)
    }

    @Test fun offlineRestoreCanClearRecommendationsWithoutNetwork() {
        val repository = Fake()
        val holder = holder(repository, listOf(video))
        holder.restoreRelated(emptyList())
        assertTrue(holder.state.value.related.isEmpty())
        assertTrue(repository.requests.isEmpty())
    }

    @Test fun detailErrorAndRequestedEpisodeArePreserved() = runBlocking {
        val repository = Fake()
        assertEquals(repository.detailResult, holder(repository).fetchDetail("episode"))
        assertEquals(listOf("episode"), repository.requests)
    }

    @Test fun restoringDetailKeepsRecommendationsAndSupportsEpisodeReplacement() {
        val holder = holder(Fake(), listOf(video))
        val detail = VideoDetail(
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
                like = 0,
                coin = 0,
                favorite = 0,
                share = 0,
                reply = 0,
            ),
            info = VideoDetailInfo(
                pubdate = 0,
                duration = 10,
                cid = 12,
                tname = "分区",
                pages = emptyList(),
            ),
        )
        holder.restoreDetail(detail)
        assertEquals(detail, holder.state.value.detail)
        holder.restoreDetail(detail.copy(
            bvid = "episode",
            info = detail.info.copy(
                cid = 13,
            ),
        ))
        assertEquals("episode", holder.state.value.detail?.bvid)
        assertEquals(listOf(video), holder.state.value.related)
    }

    @Test fun cancellationPropagatesForBothReads() = runBlocking {
        val holder = holder(Fake().apply { cancel = true })
        try { holder.fetchDetail("one"); fail("取消必须传播") } catch (_: CancellationException) { }
        try { holder.fetchRelated("one"); fail("取消必须传播") } catch (_: CancellationException) { }
    }

    /** 番剧卡片只带 season_id 进页面：必须走 PGC 读取，而不是拿空 bvid 查普通稿件。 */
    @Test fun seasonOnlyEntryLoadsPgcDetailAndPublishesEpisodeCid() = runBlocking {
        val detail = VideoDetail(
            bvid = "BV1KN4y1w784",
            aid = 901628511L,
            title = "不止考古",
            cover = "",
            desc = "",
            owner = VideoDetailOwner("UP", "", 7, ""),
            counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
            info = VideoDetailInfo(1_666_260_000L, 2747, 1_146_763_843L, "纪录片",
                pages = emptyList(), epId = 689147L, seasonId = 43161L),
        )
        val repository = Fake().apply { pgcResult = Outcome.Success(detail) }
        val selected = mutableListOf<Long>()
        val holder = holder(repository)
        val ok = holder.load("", 80, "auto", "base", resume = { false },
            onPartSelected = { selected += it }, onReady = {}, seasonId = 43161L)
        assertTrue(ok)
        assertEquals(listOf(0L to 43161L), repository.pgcRequests)
        assertEquals(listOf(1_146_763_843L), selected)
        assertEquals(detail, holder.state.value.detail)
        // 详情本身有 bvid，仍会补一次相关推荐；不应再按空 bvid 查详情。
        assertEquals(listOf(detail.bvid), repository.requests)
    }

    @Test fun failedSwitchEpisodePreservesOriginalDetailPlayInfoAndCallback() = runBlocking {
        val originalDetail = VideoDetail(
            bvid = "one", aid = 1L, title = "第一集", cover = "", desc = "",
            owner = VideoDetailOwner("UP", "", 7, ""),
            counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
            info = VideoDetailInfo(0L, 100, cid = 11L, tname = "", pages = listOf(VideoPage(11L, 1, "P1", 100))),
        )
        val originalPlayInfo = PlayInfo(emptyList(), "a1", "f1", 100_000L, emptyList())
        val nextDetail = originalDetail.copy(
            bvid = "two", aid = 2L, title = "第二集",
            info = VideoDetailInfo(0L, 120, cid = 22L, tname = "", pages = listOf(VideoPage(22L, 1, "P1", 120))),
        )
        val repo = Fake().apply { detailResult = Outcome.Success(nextDetail) }
        val partialPlayback = object : VideoPlaybackRepository {
            override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> {
                assertEquals(0, request.quality)
                assertEquals(22L, request.cid)
                return Outcome.Failure(AppError.Network("stream failed"))
            }
            override suspend fun danmaku(cid: Long, durationSec: Int): Outcome<List<DanmakuItem>> = Outcome.Success(emptyList())
            override suspend fun resumePosition(detail: VideoDetail): Outcome<Long> = Outcome.Success(0L)
        }
        val holder = VideoDetailStateHolder(repo, emptyList(), partialPlayback)
        holder.restore(originalDetail, originalPlayInfo, emptyList(), emptyList(), danmakuCid = 11L)

        var onDetailCalled = false
        val ok = holder.switchEpisode(
            bvid = "two",
            request = VideoStreamRequest(originalDetail, 80, 22L, 120, "auto", "base"),
            defaultQualityForNewVideo = { 0 },
            onDetail = { _, _ -> onDetailCalled = true },
        )

        assertFalse(ok)
        assertFalse(onDetailCalled)
        assertEquals(originalDetail, holder.state.value.detail)
        assertEquals(originalPlayInfo, holder.state.value.playInfo)
    }

    private fun q(id: Int, label: String, url: String) = Quality(id, label, 1920, 1080, "30", "avc", url)

    @Test fun requestQualityPreservesCurrentStreamOnFailureOrSilentDowngrade() = runBlocking {
        val detail = VideoDetail(
            bvid = "one", aid = 1L, title = "第一集", cover = "", desc = "",
            owner = VideoDetailOwner("UP", "", 7, ""),
            counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
            info = VideoDetailInfo(0L, 100, cid = 11L, tname = "", pages = listOf(VideoPage(11L, 1, "P1", 100))),
        )
        val initial = PlayInfo(listOf(q(80, "1080P", "v80")), "a1", "f1", 100_000L, emptyList())
        var response: Outcome<PlayInfo> = Outcome.Failure(AppError.Network("timeout"))
        val holder = VideoDetailStateHolder(Fake(), emptyList(), object : VideoPlaybackRepository {
            override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> = response
            override suspend fun danmaku(cid: Long, durationSec: Int) = Outcome.Success(emptyList<DanmakuItem>())
            override suspend fun resumePosition(detail: VideoDetail) = Outcome.Success(0L)
        })
        holder.restore(detail, initial, emptyList(), emptyList(), danmakuCid = 11L, playInfoCid = 11L)

        assertEquals(QualitySwitchResult.Unavailable, holder.requestQuality(VideoStreamRequest(detail, 112, 11L, 100, "auto", "base")))
        assertEquals(initial, holder.state.value.playInfo)
        assertNull(holder.state.value.playError)

        // 服务端静默降级（只返回 80 或视频轨为空）也应拒绝覆盖。
        response = Outcome.Success(PlayInfo(listOf(q(80, "1080P", "downgraded"), q(112, "1080P+", "")), "a2", "f2", 100_000L, emptyList()))
        assertEquals(QualitySwitchResult.Unavailable, holder.requestQuality(VideoStreamRequest(detail, 112, 11L, 100, "auto", "base")))
        assertEquals(initial, holder.state.value.playInfo)

        // 真正返回目标清晰度与有效视频轨时成功切换并更新 playInfoCid。
        val upgraded = PlayInfo(listOf(q(112, "1080P+", "v112")), "a3", "f3", 100_000L, emptyList())
        response = Outcome.Success(upgraded)
        assertEquals(QualitySwitchResult.Switched, holder.requestQuality(VideoStreamRequest(detail, 112, 11L, 100, "auto", "base")))
        assertEquals(upgraded, holder.state.value.playInfo)
        assertEquals(11L, holder.state.value.playInfoCid)
    }

    @Test fun staleRequestQualityCannotOverwriteNewerStream() = runBlocking {
        val detail = VideoDetail(
            bvid = "one", aid = 1L, title = "第一集", cover = "", desc = "",
            owner = VideoDetailOwner("UP", "", 7, ""),
            counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
            info = VideoDetailInfo(0L, 100, cid = 11L, tname = "", pages = listOf(VideoPage(11L, 1, "P1", 100))),
        )
        val firstInfo = PlayInfo(listOf(q(80, "1080P", "v80")), "a1", "f1", 100_000L, emptyList())
        val newerInfo = PlayInfo(listOf(q(64, "720P", "v64")), "a2", "f2", 100_000L, emptyList())
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val holder = VideoDetailStateHolder(Fake(), emptyList(), object : VideoPlaybackRepository {
            override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> {
                if (request.quality == 112) { started.complete(Unit); gate.await() }
                return Outcome.Success(if (request.quality == 112) PlayInfo(listOf(q(112, "1080P+", "stale")), "a", "f", 100_000L, emptyList()) else newerInfo)
            }
            override suspend fun danmaku(cid: Long, durationSec: Int) = Outcome.Success(emptyList<DanmakuItem>())
            override suspend fun resumePosition(detail: VideoDetail) = Outcome.Success(0L)
        })
        holder.restore(detail, firstInfo, emptyList(), emptyList(), danmakuCid = 11L, playInfoCid = 11L)

        val slow = async { holder.requestQuality(VideoStreamRequest(detail, 112, 11L, 100, "auto", "base")) }
        started.await()
        assertEquals(QualitySwitchResult.Switched, holder.requestQuality(VideoStreamRequest(detail, 64, 11L, 100, "auto", "base")))
        gate.complete(Unit)
        assertEquals(QualitySwitchResult.Stale, slow.await())
        assertEquals(newerInfo, holder.state.value.playInfo)
    }

    @Test fun failedSourceSwitchDropsPendingContinuation() = runBlocking {
        val detail = VideoDetail(
            bvid = "one", aid = 1L, title = "第一集", cover = "", desc = "",
            owner = VideoDetailOwner("UP", "", 7, ""),
            counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
            info = VideoDetailInfo(0L, 100, cid = 12L, tname = "", pages = listOf(VideoPage(12L, 1, "P1", 100))),
        )
        val holder = holder(Fake())
        holder.restore(detail, null, emptyList(), emptyList())
        holder.continuation.request(12L)
        holder.switchStream(VideoStreamRequest(detail, 64, cid = 12L), reloadDanmaku = false)
        assertNotNull(holder.state.value.playError)
        assertFalse(holder.continuation.consume(12L))
    }

    @Test fun failedEpisodeSwitchDropsPendingContinuation() = runBlocking {
        val detail = VideoDetail(
            bvid = "one", aid = 1L, title = "第一集", cover = "", desc = "",
            owner = VideoDetailOwner("UP", "", 7, ""),
            counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
            info = VideoDetailInfo(0L, 100, cid = 11L, tname = "", pages = listOf(VideoPage(11L, 1, "P1", 100))),
        )
        val repo = Fake().apply { detailResult = Outcome.Failure(AppError.Network("offline")) }
        val holder = holder(repo)
        holder.restore(detail, null, emptyList(), emptyList())
        holder.continuation.request(13L)
        assertFalse(
            holder.switchEpisode(
                bvid = "two",
                request = VideoStreamRequest(detail, 64, cid = 13L),
                defaultQualityForNewVideo = { 64 },
                onDetail = { _, _ -> },
            ),
        )
        assertFalse(holder.continuation.consume(13L))
    }
}
