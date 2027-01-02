package com.aritxonly.bdfun.infra.bili

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MineCollectionApiTest {

    @Test
    fun `mapRecentLikes parses app archive items with aid fallback`() {
        val data = JSONObject()
            .put("count", 2)
            .put(
                "item",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("param", "100")
                            .put("bvid", "BV1xx411c7mD")
                            .put("title", "Video One")
                            .put("cover", "http://i0.hdslb.com/bfs/archive/one.jpg")
                            .put("author", "Author A")
                            .put("mid", 11L)
                            .put("play", 1234L)
                            .put("duration", 95)
                            .put("ctime", 1700000000L),
                    )
                    .put(
                        JSONObject()
                            .put("param", "170001")
                            .put("title", "Video Two")
                            .put("cover", "https://i0.hdslb.com/bfs/archive/two.jpg")
                            .put("author", "Author B")
                            .put("mid", 22L),
                    ),
            )

        val videos = mapRecentLikes(data)
        assertEquals(2, videos.size)
        assertEquals("BV1xx411c7mD", videos[0].bvid)
        assertEquals(100L, videos[0].aid)
        assertEquals("Author A", videos[0].ownerName)
        assertEquals(95, videos[0].duration)
        assertEquals(170001L, videos[1].aid)
        assertEquals(biliAidToBvid(170001L), videos[1].bvid)
    }

    @Test
    fun `mapSubscriptionFolders filters invalid and non type 21 folders`() {
        val data = JSONObject().put(
            "list",
            JSONArray()
                .put(JSONObject().put("id", 1L).put("type", 11).put("title", "Normal Fav"))
                .put(JSONObject().put("id", 2L).put("type", 21).put("title", "该合集已失效").put("media_count", 5))
                .put(
                    JSONObject()
                        .put("id", 3L)
                        .put("type", 21)
                        .put("title", "Kotlin Series")
                        .put("media_count", 12)
                        .put("cover", "http://i0.hdslb.com/bfs/archive/series.jpg"),
                ),
        )

        val folders = mapSubscriptionFolders(data)
        assertEquals(1, folders.size)
        assertEquals(3L, folders[0].id)
        assertEquals("Kotlin Series", folders[0].title)
        assertEquals(12, folders[0].count)
    }

    @Test
    fun `mapFirstSeasonVideo returns first valid bvid video or null`() {
        val data = JSONObject()
            .put("info", JSONObject().put("upper", JSONObject().put("name", "Uploader").put("mid", 99L)))
            .put(
                "medias",
                JSONArray()
                    .put(JSONObject().put("bvid", "").put("id", 1L))
                    .put(
                        JSONObject()
                            .put("bvid", "BV1ab411c7mD")
                            .put("id", 456L)
                            .put("title", "Ep 1")
                            .put("cover", "http://i0.hdslb.com/bfs/archive/ep1.jpg")
                            .put("duration", 120)
                            .put("pubtime", 1700001000L)
                            .put("cnt_info", JSONObject().put("play", 888L)),
                    ),
            )

        val first = mapFirstSeasonVideo(data)
        assertNotNull(first)
        assertEquals("BV1ab411c7mD", first!!.bvid)
        assertEquals("Uploader", first.ownerName)
        assertEquals(888L, first.play)
        assertNull(mapFirstSeasonVideo(JSONObject()))
    }
}
