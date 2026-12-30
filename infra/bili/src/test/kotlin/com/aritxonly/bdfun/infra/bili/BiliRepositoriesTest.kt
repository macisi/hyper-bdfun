package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.FeedRepository
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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
        val (bili, _) = biliDataForTest { request ->
            assertEquals("/x/web-interface/nav", request.url.encodedPath)
            jsonResponse(request, """{"code":0,"data":{"isLogin":false}}""")
        }
        assertEquals(Outcome.Success<Any?>(null), bili.account.profile())
    }

    @Test fun logoutClearsCookieSession() {
        val (bili, jar) = biliDataForTest(
            cookies = mapOf("SESSDATA" to "sess", "DedeUserID" to "42", "buvid3" to "B3"),
        ) { request -> jsonResponse(request, """{"code":0,"data":{}}""") }
        assertTrue(bili.isLoggedIn)
        assertEquals(42L, bili.mid)
        bili.account.logout()
        assertFalse(bili.isLoggedIn)
        assertEquals(0L, bili.mid)
        assertEquals("", jar.value("SESSDATA"))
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

    @Test fun recommendationPageAndRefreshRouteParametersAndMapNetworkFailure() = runBlocking {
        val recordedQueries = mutableListOf<Pair<String, String?>>()
        var failRequests = false
        val (bili, _) = biliDataForTest(webFeed = { true }) { request ->
            if (failRequests) throw IOException("timeout")
            recordedQueries += request.url.encodedPath to request.url.queryParameter("fresh_idx")
            when (request.url.encodedPath) {
                "/x/web-interface/wbi/index/top/feed/rcmd" -> jsonResponse(
                    request,
                    """{"code":0,"data":{"item":[{"bvid":"BV1demo12345","id":101,"title":"视频","pic":"http://i0.hdslb.com/a.jpg","duration":90,"pubdate":1700000000,"owner":{"mid":7,"name":"up","face":""},"stat":{"view":10,"danmaku":2}}]}}""",
                )
                "/x/player/pagelist" -> jsonResponse(request, """{"code":0,"data":[]}""")
                else -> error("unexpected ${request.url}")
            }
        }
        val paged = bili.feed.recommend(7)
        val refreshed = bili.feed.recommendRefresh(3)
        assertTrue(paged is Outcome.Success && paged.value.single().bvid == "BV1demo12345")
        assertTrue(refreshed is Outcome.Success && refreshed.value.single().bvid == "BV1demo12345")
        assertTrue(("/x/web-interface/wbi/index/top/feed/rcmd" to "6") in recordedQueries)
        assertTrue(("/x/web-interface/wbi/index/top/feed/rcmd" to "3") in recordedQueries)

        failRequests = true
        val failure = bili.feed.recommendRefresh(4)
        assertTrue(failure is Outcome.Failure && failure.error is AppError.Network)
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
