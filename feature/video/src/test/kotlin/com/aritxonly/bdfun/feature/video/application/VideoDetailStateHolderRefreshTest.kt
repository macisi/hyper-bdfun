package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.VideoPlaybackRepository
import com.aritxonly.bdfun.core.domain.VideoRepository
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoDetailCounts
import com.aritxonly.bdfun.core.model.video.VideoDetailInfo
import com.aritxonly.bdfun.core.model.video.VideoDetailOwner
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VideoDetailStateHolderRefreshTest {
    private val detail = VideoDetail(
        bvid = "BV1test",
        aid = 1L,
        title = "t",
        cover = "",
        desc = "",
        owner = VideoDetailOwner("up", "", 2L, ""),
        counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
        info = VideoDetailInfo(0L, 60, 100L, "分区", pages = emptyList()),
    )

    private fun playInfo(url: String) = PlayInfo(
        qualities = listOf(Quality(80, "1080P", 1920, 1080, "30", "avc1", url)),
        audioUrl = "https://upos.example.com/a.m4s",
        fallbackUrl = null,
        durationMs = 60_000L,
        acceptQuality = listOf(80),
    )

    private val repo = object : VideoRepository {
        override suspend fun videoDetail(bvid: String) = Outcome.Success(detail)
        override suspend fun related(bvid: String) = Outcome.Success(emptyList<VideoItem>())
    }

    @Test fun twoPhaseRefreshDefersStateUpdateUntilCommit() = runBlocking {
        val oldInfo = playInfo("https://upos.example.com/old.m4s?deadline=1000")
        val freshInfo = playInfo("https://upos.example.com/new.m4s?deadline=9000")
        val holder = VideoDetailStateHolder(
            repository = repo,
            playback = object : VideoPlaybackRepository {
                override suspend fun playInfo(request: VideoStreamRequest) = Outcome.Success(freshInfo)
                override suspend fun danmaku(cid: Long, durationSec: Int) = Outcome.Success(emptyList<DanmakuItem>())
                override suspend fun resumePosition(detail: VideoDetail) = Outcome.Success(0L)
            },
        )
        holder.restore(detail, oldInfo, emptyList(), emptyList())

        val pair = holder.refreshPlayInfo(VideoStreamRequest(detail, 80))
        assertNotNull(pair)
        assertEquals(oldInfo, holder.state.value.playInfo)

        pair!!.second.invoke()
        assertEquals(freshInfo, holder.state.value.playInfo)
    }

    @Test fun staleRefreshIsDiscardedWhenStreamSwitchedMidFlight() = runBlocking {
        val staleGate = CompletableDeferred<Outcome<PlayInfo>>()
        val refreshStarted = CompletableDeferred<Unit>()
        val switchedInfo = playInfo("https://upos.example.com/switched.m4s?deadline=9999")
        val holder = VideoDetailStateHolder(
            repository = repo,
            playback = object : VideoPlaybackRepository {
                override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> =
                    if (request.quality == 80) {
                        refreshStarted.complete(Unit)
                        staleGate.await()
                    } else {
                        Outcome.Success(switchedInfo)
                    }
                override suspend fun danmaku(cid: Long, durationSec: Int) = Outcome.Success(emptyList<DanmakuItem>())
                override suspend fun resumePosition(detail: VideoDetail) = Outcome.Success(0L)
            },
        )
        holder.restore(detail, playInfo("https://upos.example.com/old.m4s"), emptyList(), emptyList())

        val refreshing = async { holder.refreshPlayInfo(VideoStreamRequest(detail, 80)) }
        refreshStarted.await()
        holder.switchStream(VideoStreamRequest(detail, 116), reloadDanmaku = false)
        assertEquals(switchedInfo, holder.state.value.playInfo)

        staleGate.complete(Outcome.Success(playInfo("https://upos.example.com/stale.m4s")))
        val result = refreshing.await()
        assertNull(result)
        assertEquals(switchedInfo, holder.state.value.playInfo)
    }
}
