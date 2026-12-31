package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.DynamicReportReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class BiliFeedDetailRepositoryTest {
    @Test fun detailAndIpPreserveQueryParametersAndFallbackSemantics() = runBlocking {
        var requestedId: String? = null
        var requestedMid: String? = null
        val (bili, _) = biliDataForTest { request ->
            when (request.url.encodedPath) {
                "/x/polymer/web-dynamic/v1/detail" -> {
                    requestedId = request.url.queryParameter("id")
                    jsonResponse(request, """{"code":0,"data":{}}""")
                }
                "/x/space/wbi/acc/info" -> {
                    requestedMid = request.url.queryParameter("mid")
                    jsonResponse(request, """{"code":0,"data":{}}""")
                }
                "/x/v2/space" -> jsonResponse(request, """{"code":0,"data":{}}""")
                else -> error("unexpected ${request.url}")
            }
        }
        assertEquals(Outcome.Success(null), bili.feedDetail.detail("1234567890123456789"))
        assertEquals("1234567890123456789", requestedId)
        assertEquals(Outcome.Success(""), bili.feedDetail.userIpLocation(2283296))
        assertEquals("2283296", requestedMid)
    }

    @Test fun userIpLocationFallsBackToAppSpaceLocationTag() = runBlocking {
        val (bili, _) = biliDataForTest { request ->
            when (request.url.encodedPath) {
                "/x/space/wbi/acc/info" -> jsonResponse(request, """{"code":0,"data":{}}""")
                "/x/v2/space" -> jsonResponse(
                    request,
                    """{"code":0,"data":{"card":{"space_tag":[{"type":"location","title":"IP属地：上海"}]}}}""",
                )
                else -> error("unexpected ${request.url}")
            }
        }
        assertEquals(Outcome.Success("上海"), bili.feedDetail.userIpLocation(2283296))
    }

    @Test fun isFollowingMapsRelationAttributesAndReportForwardsReason() = runBlocking {
        var reportedPath = ""
        val (bili, _) = biliDataForTest(
            cookies = mapOf("buvid3" to "TESTBUVID3", "SESSDATA" to "TESTSESS", "bili_jct" to "TESTCSRF"),
        ) { request ->
            when (request.url.encodedPath) {
                "/x/relation" -> jsonResponse(request, """{"code":0,"data":{"attribute":6}}""")
                "/x/dynamic/feed/dynamic_report/add" -> {
                    reportedPath = request.url.encodedPath
                    jsonResponse(request, """{"code":0,"data":{}}""")
                }
                else -> error("unexpected ${request.url}")
            }
        }
        assertEquals(Outcome.Success(true), bili.feedDetail.isFollowing(2283296))
        assertEquals(
            Outcome.Success(Unit),
            bili.feedDetail.reportDynamic("123", 2283296, DynamicReportReason.entries.first()),
        )
        assertEquals("/x/dynamic/feed/dynamic_report/add", reportedPath)
    }

    @Test fun falseLikeResultPreservesServerPayloadAndCancellationPropagates() = runBlocking {
        var seenPath = ""
        val (bili, _) = biliDataForTest { request ->
            seenPath = request.url.encodedPath
            jsonResponse(request, """{"code":-400,"message":"nope"}""")
        }
        assertEquals(Outcome.Success(false), bili.feedDetail.like("one", false))
        assertEquals("/x/dynamic/feed/dyn/thumb", seenPath)

        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val (blocking, _) = biliDataForTest { request ->
            entered.countDown()
            release.await(2, TimeUnit.SECONDS)
            jsonResponse(request, """{"code":0,"data":{}}""")
        }
        var cancelled = false
        val job = launch(Dispatchers.Default) {
            try {
                blocking.feedDetail.detail("one")
                fail("取消必须传播")
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
        }
        assertTrue(entered.await(2, TimeUnit.SECONDS))
        job.cancelAndJoin()
        release.countDown()
        assertTrue(cancelled)
    }
}
