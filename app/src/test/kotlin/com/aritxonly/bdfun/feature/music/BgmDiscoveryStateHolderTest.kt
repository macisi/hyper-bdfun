package com.aritxonly.bdfun.feature.music

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.BgmRepository
import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.music.BgmRecommendVideo
import com.aritxonly.bdfun.core.model.music.BgmStats
import com.aritxonly.bdfun.core.model.music.BgmTrackSummary
import com.aritxonly.bdfun.feature.music.application.BGM_VIDEO_PAGE_STEP
import com.aritxonly.bdfun.feature.music.application.BgmDiscoveryStateHolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BgmDiscoveryStateHolderTest {
    private class FakeBgmRepository : BgmRepository {
        var tracksResult: Outcome<List<BgmTrackSummary>> = Outcome.Success(emptyList())
        var detailHandler: suspend (String) -> Outcome<BgmDetail> = { id ->
            Outcome.Success(BgmDetail(musicId = id, title = "曲目-$id"))
        }
        var videosHandler: suspend (String) -> Outcome<List<BgmRecommendVideo>> = { Outcome.Success(emptyList()) }
        var wishResult: Outcome<Boolean> = Outcome.Success(true)

        override suspend fun videoBgms(aid: Long, cid: Long) = tracksResult
        override suspend fun detail(musicId: String) = detailHandler(musicId)
        override suspend fun recommendVideos(musicId: String) = videosHandler(musicId)
        override suspend fun setWishListen(musicId: String, wish: Boolean) = wishResult
    }

    @Test
    fun fallsBackToSingleTrackWhenMultipleListFailsAndDedupesVideos() = runBlocking {
        val repo = FakeBgmRepository().apply {
            tracksResult = Outcome.Failure(AppError.Network("boom"))
            videosHandler = {
                Outcome.Success(
                    listOf(
                        BgmRecommendVideo(1L, "BV1a", title = "A", cover = ""),
                        BgmRecommendVideo(1L, "BV1a", title = "A-dup", cover = ""),
                    ),
                )
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val holder = BgmDiscoveryStateHolder(repo, scope)
            holder.open(aid = 10L, cid = 20L, initialMusicId = "MA1")

            val state = holder.state.value
            assertEquals(1, state.tracks.size)
            assertEquals("曲目-MA1", state.tracks[0].title)
            assertEquals(1, state.videos.size)
            assertNull(state.detailError)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun discardsStaleDetailResponseWhenSwitchingTracks() = runBlocking {
        val gateA = CompletableDeferred<Outcome<BgmDetail>>()
        val repo = FakeBgmRepository().apply {
            tracksResult = Outcome.Success(listOf(BgmTrackSummary("MA1", "A"), BgmTrackSummary("MA2", "B")))
            detailHandler = { id ->
                if (id == "MA1") gateA.await() else Outcome.Success(BgmDetail("MA2", "新曲目"))
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val holder = BgmDiscoveryStateHolder(repo, scope)
            holder.open(aid = 10L, cid = 20L, initialMusicId = "MA1")
            holder.selectTrack("MA2")
            gateA.complete(Outcome.Success(BgmDetail("MA1", "过期曲目")))

            assertEquals("MA2", holder.state.value.selectedMusicId)
            assertEquals("新曲目", holder.state.value.detail?.title)
            assertNotNull(holder.state.value.detail)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun togglesWishWithRollbackAndProgressiveVideoSlicing() = runBlocking {
        var loggedIn = false
        val repo = FakeBgmRepository().apply {
            detailHandler = { id ->
                Outcome.Success(BgmDetail(musicId = id, title = "T", stats = BgmStats(wishCount = 10L, wishListen = false)))
            }
            videosHandler = {
                Outcome.Success((1..45).map { BgmRecommendVideo(it.toLong(), "BV1v$it", title = "V$it", cover = "") })
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val holder = BgmDiscoveryStateHolder(repo, scope, isLoggedIn = { loggedIn })
            holder.open(aid = 10L, cid = 20L, initialMusicId = "MA1")
            assertEquals(BGM_VIDEO_PAGE_STEP, holder.state.value.visibleVideos.size)
            assertTrue(holder.state.value.hasMoreVideos)
            holder.loadMoreVideos()
            assertEquals(45, holder.state.value.visibleVideos.size)
            assertFalse(holder.state.value.hasMoreVideos)

            assertEquals("请先登录", holder.toggleWishListen())
            assertEquals(10L, holder.state.value.detail?.wishCount)

            loggedIn = true
            repo.wishResult = Outcome.Failure(AppError.Network("boom"))
            holder.toggleWishListen()
            assertFalse(holder.state.value.detail?.wishListen == true)
            assertEquals(10L, holder.state.value.detail?.wishCount)

            repo.wishResult = Outcome.Success(true)
            assertEquals("已加入想听", holder.toggleWishListen())
            assertTrue(holder.state.value.detail?.wishListen == true)
            assertEquals(11L, holder.state.value.detail?.wishCount)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun discardsStaleRetryDetailWhenSecondRetryStarts() = runBlocking {
        val firstRetry = CompletableDeferred<Outcome<BgmDetail>>()
        var calls = 0
        val repo = FakeBgmRepository().apply {
            detailHandler = { id ->
                calls++
                when (calls) {
                    1 -> Outcome.Failure(AppError.Network("init fail"))
                    2 -> firstRetry.await()
                    else -> Outcome.Success(BgmDetail(musicId = id, title = "最新重试"))
                }
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val holder = BgmDiscoveryStateHolder(repo, scope)
            holder.open(aid = 10L, cid = 20L, initialMusicId = "MA1")
            holder.retryDetail()
            holder.retryDetail()
            firstRetry.complete(Outcome.Success(BgmDetail(musicId = "MA1", title = "过期重试")))
            assertEquals("最新重试", holder.state.value.detail?.title)
        } finally {
            scope.cancel()
        }
    }
}
