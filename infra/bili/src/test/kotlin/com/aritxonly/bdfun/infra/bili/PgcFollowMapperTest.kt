package com.aritxonly.bdfun.infra.bili

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PgcFollowMapperTest {
    @Test fun mapsPgcFollowPageWithTotalHasMoreProgressAndStatus() {
        val data = JSONObject(
            """
            {
              "total": 42,
              "pn": 1,
              "ps": 30,
              "list": [
                {
                  "season_id": 45678,
                  "title": "凡人修仙传",
                  "cover": "https://i0.hdslb.com/bfs/bangumi/cover.jpg",
                  "badge": "独家",
                  "progress": "看到第12话 03:21",
                  "follow_status": 2,
                  "new_ep": { "index_show": "更新至第15话" }
                }
              ]
            }
            """.trimIndent(),
        )
        val first = mapPgcFollowPage(data, page = 1, pageSize = 30)
        assertEquals(42, first.total)
        assertTrue(first.hasMore)
        assertEquals("看到第12话 03:21", first.items[0].progress)
        assertEquals(2, first.items[0].followStatus)
        assertEquals("更新至第15话", first.items[0].indexShow)

        val second = mapPgcFollowPage(data, page = 2, pageSize = 30)
        assertFalse(second.hasMore)
    }
}
