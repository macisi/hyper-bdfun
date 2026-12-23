package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.FeedRepository
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class BiliRepositoriesTest {
    private fun sampleVideo(bvid: String) = VideoItem(
        bvid = bvid,
        aid = 1L,
        title = bvid,
        cover = "",
        ownerName = "up",
        ownerFace = "",
        ownerMid = 1L,
        play = 0L,
        danmaku = 0L,
        duration = 60,
        pubdate = 0L,
    )

    @Test fun anonymousProfileIsSuccessfulNull() = runBlocking {
        val repo = BiliAccountRepository({ null }, { error("unused") }, { error("unused") }, {})
        assertEquals(Outcome.Success<Any?>(null), repo.profile())
    }

    @Test fun logoutDelegatesExactlyOnce() {
        var calls = 0
        val repo = BiliAccountRepository({ null }, { error("unused") }, { error("unused") }, { calls++ })
        repo.logout()
        assertEquals(1, calls)
    }

    @Test fun loginAndRiskErrorsKeepTheirDomainMeaning() = runBlocking {
        assertEquals(Outcome.Failure(AppError.LoginExpired), biliOutcome<Int> { throw BiliException(-101, "login") })
        assertEquals(Outcome.Failure(AppError.RiskControl("risk")), biliOutcome<Int> { throw BiliException(-412, "risk") })
    }

    @Test fun generatedParsingAndTransportFailuresAreSeparated() = runBlocking {
        assertEquals(Outcome.Failure(AppError.Parsing("数据解析失败")), biliOutcome<Int> { throw BiliException(-1, "数据解析失败") })
        assertEquals(Outcome.Failure(AppError.Network("offline")), biliOutcome<Int> { throw IOException("offline") })
        assertEquals(Outcome.Failure(AppError.Unknown("gone")), biliOutcome<Int> { throw BiliException(62002, "gone") })
    }

    @Test fun cancellationIsNeverReportedAsNetworkFailure() = runBlocking {
        try {
            biliOutcome<Int> { throw CancellationException("cancel") }
            fail("取消必须继续传播")
        } catch (e: CancellationException) {
            assertEquals("cancel", e.message)
        }
    }

    @Test fun recommendationPageReachesInjectedSource() = runBlocking {
        var page = 0
        val repo = BiliFeedRepository({ page = it; emptyList() }, { error("unused") })
        assertEquals(Outcome.Success(emptyList<Any>()), repo.recommend(7))
        assertEquals(7, page)
    }

    @Test fun recommendRefreshRoutesToDedicatedRefreshSourceAndMapsErrors() = runBlocking {
        val paged = mutableListOf<Int>()
        val refreshed = mutableListOf<Int>()
        var failRefresh = false
        val item = sampleVideo("BV1refresh")
        val repo = BiliFeedRepository(
            loadRecommendations = { page -> paged += page; emptyList() },
            loadFeeds = { error("unused") },
            refreshRecommendations = { batch ->
                refreshed += batch
                if (failRefresh) throw IOException("timeout")
                listOf(item)
            },
        )
        assertEquals(Outcome.Success(listOf(item)), repo.recommendRefresh(3))
        assertEquals(Outcome.Success(emptyList<VideoItem>()), repo.recommend(2))
        assertEquals(listOf(3), refreshed)
        assertEquals(listOf(2), paged)

        failRefresh = true
        assertEquals(Outcome.Failure(AppError.Network("timeout")), repo.recommendRefresh(4))
        assertEquals(listOf(3, 4), refreshed)
    }

    @Test fun defaultFeedRepositoryRecommendRefreshDelegatesToRecommend() = runBlocking {
        val recorded = mutableListOf<Int>()
        val fake = object : FeedRepository {
            override suspend fun recommend(page: Int): Outcome<List<VideoItem>> {
                recorded += page
                return Outcome.Success(emptyList())
            }
            override suspend fun dynamics(offset: String): Outcome<FeedPage> = error("unused")
        }
        assertEquals(Outcome.Success(emptyList<VideoItem>()), fake.recommendRefresh(5))
        assertEquals(listOf(5), recorded)
    }

    @Test fun webAndAppRecommendParametersHonorRefreshBatchAndPullFlag() {
        // Load-more / initial paging maps 1-based page -> 0-based index, pull=true only on index 0.
        val initialIdx = resolveRecommendRequestIndex(freshIndex = 1, isRefresh = false)
        assertEquals(0, initialIdx)
        val initialWeb = buildWebRecommendParams(initialIdx)
        assertEquals("0", initialWeb["fresh_idx"])
        assertEquals("0", initialWeb["brush"])
        val initialApp = buildAppRecommendParams(initialIdx, isRefresh = false)
        assertEquals("0", initialApp["idx"])
        assertEquals("true", initialApp["pull"])

        val loadMoreIdx = resolveRecommendRequestIndex(freshIndex = 3, isRefresh = false)
        assertEquals(2, loadMoreIdx)
        val loadMoreWeb = buildWebRecommendParams(loadMoreIdx)
        assertEquals("2", loadMoreWeb["fresh_idx"])
        assertEquals("2", loadMoreWeb["brush"])
        val loadMoreApp = buildAppRecommendParams(loadMoreIdx, isRefresh = false)
        assertEquals("2", loadMoreApp["idx"])
        assertEquals("false", loadMoreApp["pull"])

        // Pull-to-refresh sends batch directly: Web fresh_idx=batch & brush=batch; App idx=batch & pull=true.
        val refreshIdx = resolveRecommendRequestIndex(freshIndex = 4, isRefresh = true)
        assertEquals(4, refreshIdx)
        val refreshWeb = buildWebRecommendParams(refreshIdx)
        assertEquals("4", refreshWeb["fresh_idx"])
        assertEquals("4", refreshWeb["brush"])
        val refreshApp = buildAppRecommendParams(refreshIdx, isRefresh = true)
        assertEquals("4", refreshApp["idx"])
        assertEquals("true", refreshApp["pull"])
    }

    @Test fun fetchRecommendWithFallbackPropagatesRefreshBatchAndFlagToFallback() = runBlocking {
        val webCalls = mutableListOf<Int>()
        val appCalls = mutableListOf<Pair<Int, Boolean>>()
        val resolvedSources = mutableListOf<Pair<String, Int>>()
        val fallbackVideo = sampleVideo("BV1fallback")

        val items = fetchRecommendWithFallback(
            freshIndex = 6,
            web = true,
            isRefresh = true,
            fetchWeb = { idx ->
                webCalls += idx
                emptyList()
            },
            fetchApp = { idx, refresh ->
                appCalls += idx to refresh
                listOf(fallbackVideo)
            },
            onResolved = { source, idx, _ -> resolvedSources += source to idx },
        )

        assertEquals(listOf(fallbackVideo), items)
        assertEquals(listOf(6), webCalls)
        assertEquals(listOf(6 to true), appCalls)
        assertEquals(listOf("web->app-fallback" to 6), resolvedSources)
    }
}
