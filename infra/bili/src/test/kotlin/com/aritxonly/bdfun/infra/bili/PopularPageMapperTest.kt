package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.infra.bili.mapper.readPopularPage
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * 样本来源：2026-11-19 匿名请求 `https://api.bilibili.com/x/web-interface/popular?pn=1&ps=5`，
 * 只保留列表第一项的必要字段，并把 title 截短，避免把整段真实标题当测试数据。
 */
class PopularPageMapperTest {
    private val sample = """
        {"code":0,"message":"OK","data":{"list":[
          {"aid":117637157751172,"cid":43721230307,"bvid":"BV1NDsS6UE8D","pic":"http://i1.hdslb.com/bfs/archive/cover.jpg",
           "title":"【侠盗猎车手6】4K 最高画质","pubdate":1795000925,"duration":29840,"tname":"单机游戏",
           "owner":{"mid":360046931,"name":"11的游戏世界","face":"https://i2.hdslb.com/bfs/face/avatar.jpg"},
           "stat":{"view":2397881,"danmaku":13884,"like":43676}},
          {"aid":1,"bvid":"","title":"没有 bvid 的脏数据"}
        ],"no_more":false}}
    """.trimIndent()

    @Test fun mapsRealSampleFields() {
        val page = readPopularPage(JSONObject(sample).getJSONObject("data"))
        assertEquals(1, page.videos.size)
        val video = page.videos.single()
        assertEquals("BV1NDsS6UE8D", video.bvid)
        assertEquals(117637157751172L, video.aid)
        assertEquals("【侠盗猎车手6】4K 最高画质", video.title)
        assertEquals(2397881L, video.play)
        assertEquals(13884L, video.danmaku)
        assertEquals(29840, video.duration)
        assertEquals("11的游戏世界", video.ownerName)
        assertEquals(360046931L, video.ownerMid)
        assertEquals(43721230307L, video.cid)
    }

    @Test fun noMoreFlagDrivesPagination() {
        assertTrue(readPopularPage(JSONObject(sample).getJSONObject("data")).hasMore)
        val finished = JSONObject("""{"list":[{"bvid":"BV1xx411c7mD","title":"t"}],"no_more":true}""")
        assertFalse(readPopularPage(finished).hasMore)
    }

    @Test fun emptyPageStopsPagingEvenWithoutNoMore() {
        val empty = JSONObject("""{"list":[],"no_more":false}""")
        assertFalse(readPopularPage(empty).hasMore)
    }

    @Test fun rankingRequestUsesWbiSignatureAndMapsRealSample() = runBlocking {
        // 样本按 `/x/web-interface/ranking/v2?rid=0&type=all` 真实返回结构裁剪，保留 rcmd_reason、dimension 与脏数据项。
        val rankingJson = """
            {
              "code": 0,
              "message": "0",
              "data": {
                "note": "根据稿件内容质量等综合得分排名",
                "list": [
                  {
                    "aid": 117637157751172,
                    "cid": 43721230307,
                    "bvid": "BV1RankSample1",
                    "pic": "http://i1.hdslb.com/bfs/archive/rank1.jpg",
                    "title": "全站榜首样片",
                    "pubdate": 1795000925,
                    "duration": 145,
                    "tname": "动画",
                    "rcmd_reason": {"content": "百万播放"},
                    "owner": {"mid": 360046931, "name": "榜首UP", "face": "https://i2.hdslb.com/bfs/face/rank.jpg"},
                    "stat": {"view": 3264000, "danmaku": 12000, "like": 250000},
                    "dimension": {"width": 1920, "height": 1080}
                  },
                  {"aid": 2, "bvid": "", "title": "缺失 bvid 脏数据"}
                ]
              }
            }
        """.trimIndent()
        var capturedPath = ""
        var capturedRid: String? = null
        var capturedType: String? = null
        var capturedWrid: String? = null
        var capturedWts: String? = null
        val (bili, _) = biliDataForTest { request ->
            when (request.url.encodedPath) {
                "/x/web-interface/ranking/v2" -> {
                    capturedPath = request.url.encodedPath
                    capturedRid = request.url.queryParameter("rid")
                    capturedType = request.url.queryParameter("type")
                    capturedWrid = request.url.queryParameter("w_rid")
                    capturedWts = request.url.queryParameter("wts")
                    jsonResponse(request, rankingJson)
                }
                "/x/player/pagelist" -> jsonResponse(request, """{"code":0,"data":[]}""")
                else -> error("unexpected ${request.url}")
            }
        }

        val outcome = bili.popular.ranking(0)
        assertEquals("/x/web-interface/ranking/v2", capturedPath)
        assertEquals("0", capturedRid)
        assertEquals("all", capturedType)
        assertFalse(capturedWrid.isNullOrBlank())
        assertFalse(capturedWts.isNullOrBlank())
        assertTrue(outcome is Outcome.Success)
        val videos = (outcome as Outcome.Success).value
        assertEquals(1, videos.size)
        val top = videos.single()
        assertEquals("BV1RankSample1", top.bvid)
        assertEquals("全站榜首样片", top.title)
        assertEquals("百万播放", top.reason)
        assertEquals(3264000L, top.play)
        assertEquals(1795000925L, top.pubdate)
        assertEquals("榜首UP", top.ownerName)
    }

    @Test fun rankingNetworkFailureMapsToNetworkOutcome() = runBlocking {
        val (bili, _) = biliDataForTest { throw IOException("offline") }
        val outcome = bili.popular.ranking(0)
        assertTrue(outcome is Outcome.Failure && outcome.error is AppError.Network)
    }
}
