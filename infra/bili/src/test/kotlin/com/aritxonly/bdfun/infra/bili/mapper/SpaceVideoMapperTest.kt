package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SpaceVideoMapperTest {
    @Test fun mapAppSubmissionsParsesProgressAndLastSubmissionMarker() {
        val data = JSONObject()
            .put("has_next", false)
            .put("item", JSONArray()
                .put(JSONObject()
                    .put("param", "101")
                    .put("bvid", "BV1xx411c7mD")
                    .put("title", "第一条")
                    .put("cover", "https://i0.hdslb.com/a.jpg")
                    .put("author", "UP")
                    .put("play", 1000)
                    .put("danmaku", 12)
                    .put("duration", 200)
                    .put("ctime", 1700000000L)
                    .put("first_cid", 501L)
                    .put("history", JSONObject().put("progress", 50L).put("duration", 200L)))
                .put(JSONObject()
                    .put("param", "102")
                    .put("bvid", "BV1xx411c7mE")
                    .put("title", "第二条")
                    .put("cover", "")
                    .put("author", "UP")
                    .put("play", 2000)
                    .put("danmaku", 34)
                    .put("duration", 120)
                    .put("ctime", 1700000100L)
                    .put("history", JSONObject().put("progress", -1L))))

        val items = mapAppSubmissions(data, 7L)
        assertEquals(2, items.size)
        assertEquals(0.25f, items[0].extras.submissionProgress!!, 0.001f)
        assertFalse(items[0].extras.lastSubmission)
        assertEquals(1f, items[1].extras.submissionProgress!!, 0.001f)
        assertTrue(items[1].extras.lastSubmission)
    }

    @Test fun mapAppSubmissionsHandlesEmptyZeroCountAndRejectsMissingItemOtherwise() {
        assertTrue(mapAppSubmissions(JSONObject().put("count", 0), 7L).isEmpty())
        assertThrows(IllegalStateException::class.java) {
            mapAppSubmissions(JSONObject().put("count", 3), 7L)
        }
    }
}
