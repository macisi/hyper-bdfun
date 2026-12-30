package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.AutoCdnCache
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.model.settings.AUTO_CDN_ID
import com.aritxonly.bdfun.core.model.settings.AutoCdnSnapshot
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoDetailCounts
import com.aritxonly.bdfun.core.model.video.VideoDetailInfo
import com.aritxonly.bdfun.core.model.video.VideoDetailOwner
import com.aritxonly.bdfun.core.model.video.VideoDimension
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.infra.bili.message.imCodec
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class BiliDataIntegrationTest {
    private fun loadJsonFixture(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("json/$name")) {
            "missing fixture json/$name"
        }.bufferedReader().readText()

    @Test fun videoDetailAndDimensionCacheWorkEndToEnd() = runBlocking {
        val fixture = loadJsonFixture("video-detail-1.json")
        val bvid = JSONObject(fixture).getJSONObject("data").getString("bvid")
        val (bili, _) = biliDataForTest { request ->
            when (request.url.encodedPath) {
                "/x/web-interface/view" -> {
                    assertEquals(bvid, request.url.queryParameter("bvid"))
                    jsonResponse(request, fixture)
                }
                "/x/player/pagelist" -> jsonResponse(
                    request,
                    """{"code":0,"data":[{"cid":1,"dimension":{"width":1080,"height":1920,"rotate":0}}]}""",
                )
                else -> error("unexpected ${request.url}")
            }
        }
        val outcome = bili.video.videoDetail(bvid)
        assertTrue(outcome is Outcome.Success)
        val detail = (outcome as Outcome.Success).value
        assertEquals(bvid, detail.bvid)

        bili.prefetchVideoDimensions(
            listOf(
                VideoItem(
                    bvid = bvid, aid = detail.aid, title = detail.title, cover = "",
                    ownerName = "", ownerFace = "", ownerMid = 0L, play = 0L,
                    danmaku = 0L, duration = detail.duration, pubdate = 0L,
                ),
            ),
        )
        var cached: VideoDimension? = null
        val deadline = System.currentTimeMillis() + 2_000L
        while (cached == null && System.currentTimeMillis() < deadline) {
            cached = bili.cachedVideoDimension(bvid)
            if (cached == null) Thread.sleep(10)
        }
        assertEquals(VideoDimension(1080, 1920), cached)
    }

    @Test fun dynamicBadgeSupportsGrpcRedCountBaselineAndUpdateCount() = runBlocking {
        val (bili, _) = biliDataForTest(
            cookies = mapOf("buvid3" to "B3", "access_key" to "TEST_ACCESS"),
        ) { request ->
            when (request.url.encodedPath) {
                "/bilibili.app.dynamic.v1.Dynamic/DynRed" -> {
                    val payload = imCodec.encode(
                        "bilibili.app.dynamic.v1.DynRedReply",
                        JSONObject().put("dyn_red_item", JSONObject().put("count", 5)),
                    )
                    val frame = ByteBuffer.allocate(5 + payload.size).put(0).putInt(payload.size).put(payload).array()
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("grpc-status", "0")
                        .body(frame.toResponseBody("application/grpc".toMediaType()))
                        .build()
                }
                "/x/polymer/web-dynamic/v1/feed/all" ->
                    jsonResponse(request, """{"code":0,"data":{"update_baseline":"base_123"}}""")
                "/x/polymer/web-dynamic/v1/feed/all/update" -> {
                    assertEquals("base_123", request.url.queryParameter("update_baseline"))
                    jsonResponse(request, """{"code":0,"data":{"update_num":4}}""")
                }
                else -> error("unexpected ${request.url}")
            }
        }
        assertEquals(Outcome.Success(5), bili.dynamicBadge.redCount())
        assertEquals(Outcome.Success("base_123"), bili.dynamicBadge.updateBaseline())
        assertEquals(Outcome.Success(4), bili.dynamicBadge.updateCount("base_123"))
    }

    @Test fun apiErrorCodesMapToStructuredDomainErrorsEndToEnd() = runBlocking {
        var code = -101
        val (bili, _) = biliDataForTest { request ->
            jsonResponse(request, """{"code":$code,"message":"err_$code"}""")
        }
        assertEquals(Outcome.Failure(AppError.LoginExpired), bili.video.videoDetail("BV1xx411c7mD"))
        code = -412
        val risk = bili.video.videoDetail("BV1xx411c7mD")
        assertTrue(risk is Outcome.Failure && risk.error is AppError.RiskControl)
    }

    @Test fun searchMentionUsersAndRelationFollowingsMapPayloadsAndRawErrors() = runBlocking {
        val (bili, _) = biliDataForTest(
            cookies = mapOf("buvid3" to "B3", "DedeUserID" to "100"),
        ) { request ->
            when (request.url.encodedPath) {
                "/x/polymer/web-dynamic/v1/mention/search" -> jsonResponse(
                    request,
                    """{"code":0,"data":{"groups":[{"items":[{"uid":"88","name":"测试UP","face":"http://i0.hdslb.com/f.jpg","fans":12}]}]}}""",
                )
                "/x/relation/followings" -> {
                    val page = request.url.queryParameter("pn")
                    if (page == "1") {
                        jsonResponse(
                            request,
                            """{"code":0,"data":{"list":[{"mid":99,"uname":"关注UP","face":"http://i0.hdslb.com/g.jpg","sign":"hi"}]}}""",
                        )
                    } else {
                        jsonResponse(request, """{"code":0,"data":{"list":[]}}""")
                    }
                }
                else -> error("unexpected ${request.url}")
            }
        }
        val mentions = bili.search.mentionUsers("测试")
        assertTrue(mentions is Outcome.Success && mentions.value.single().mid == 88L)
        val followings = bili.relation.followings()
        assertTrue(followings is Outcome.Success && followings.value.single().mid == 99L)
    }

    @Test fun playbackRoutingSeparatesUgcAndPgcAndAppliesAutomaticCdnHost() = runBlocking {
        val visited = mutableListOf<String>()
        val cache = object : AutoCdnCache {
            override fun read() = AutoCdnSnapshot(bestId = "ali", bestSpeed = 18.0, measuredAt = System.currentTimeMillis())
            override fun write(snapshot: AutoCdnSnapshot) = Unit
        }
        val dashPayload =
            """{"dash":{"video":[{"id":80,"baseUrl":"https://upos-sz-origin.bilivideo.com/upgcxcode/v.m4s","bandwidth":2000,"codecs":"avc1","codecid":7,"width":1920,"height":1080,"frameRate":"30","mimeType":"video/mp4"}],"audio":[{"id":30280,"baseUrl":"https://upos-sz-origin.bilivideo.com/upgcxcode/a.m4a","bandwidth":192,"codecs":"mp4a","mimeType":"audio/mp4"}]},"accept_quality":[80],"accept_description":["1080P"]}"""
        val (bili, _) = biliDataForTest(autoCdnCache = cache) { request ->
            visited += request.url.encodedPath
            when (request.url.encodedPath) {
                "/x/player/wbi/playurl" -> jsonResponse(request, """{"code":0,"data":$dashPayload}""")
                "/ogv/player/playview" -> jsonResponse(request, """{"code":0,"data":{"video_info":$dashPayload}}""")
                else -> error("unexpected ${request.url}")
            }
        }
        assertEquals("ali", bili.automaticCdn.currentService()?.id)

        val ugcDetail = VideoDetail(
            bvid = "BV1ugc", aid = 10L, title = "UGC", cover = "", desc = "",
            owner = VideoDetailOwner("up", "", 1L, ""),
            counts = VideoDetailCounts(0L, 0L, 0L, 0L, 0L, 0L, 0L),
            info = VideoDetailInfo(pubdate = 0L, duration = 60, cid = 100L, tname = "", pages = emptyList()),
        )
        val ugcPlay = bili.videoPlayback.playInfo(
            VideoStreamRequest(ugcDetail, quality = 80, cdnService = AUTO_CDN_ID),
        )
        assertTrue(ugcPlay is Outcome.Success)
        assertTrue(
            (ugcPlay as Outcome.Success).value.qualities.first().videoUrl
                .startsWith("https://upos-sz-mirrorali.bilivideo.com/"),
        )

        val pgcDetail = ugcDetail.copy(
            bvid = "BV1pgc",
            info = ugcDetail.info.copy(epId = 55L, seasonId = 66L),
        )
        val pgcPlay = bili.videoPlayback.playInfo(
            VideoStreamRequest(pgcDetail, quality = 80, cdnService = AUTO_CDN_ID),
        )
        assertTrue(pgcPlay is Outcome.Success)
        assertEquals(listOf("/x/player/wbi/playurl", "/ogv/player/playview"), visited)
    }
}
