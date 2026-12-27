package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.pgcBannerPageName
import com.aritxonly.bdfun.core.model.home.HomeChannel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PgcHomeBannerApiTest {
    @Test fun channelNamesMatchOfficialParameters() {
        assertEquals("bangumi_tab", pgcBannerPageName(HomeChannel.Bangumi))
        assertEquals("cinema_tab", pgcBannerPageName(HomeChannel.Cinema))
        assertNull(pgcBannerPageName(HomeChannel.Live))
    }

    @Test fun parsesBannerByTypeAndAppliesFallbacks() {
        val root = JSONObject("""
            {"code":0,"data":{"modules":[
              {"type":"OTHER","module_data":{"items":[{"bg_img":"wrong"}]}},
              {"type":"BANNER","module_data":{"items":[
                {"bg_img":" https://image/1 ","title":"  ","sub_title":" 副标题 ","url":" https://www.bilibili.com/bangumi/play/ep123 "},
                {"bg_img":" ","cover":" https://image/2 ","title":" 标题 "},
                {"bg_img":"https://image/3","title":" ","sub_title":" "},
                {"bg_img":" ","cover":" "}
              ]}}
            ]}}
        """.trimIndent())
        val items = mapPgcHomeBanners(root)
        assertEquals(3, items.size)
        assertEquals("https://image/1", items[0].imageUrl)
        assertNull(items[0].coverUrl)
        assertEquals("副标题", items[0].title)
        assertEquals("https://www.bilibili.com/bangumi/play/ep123", items[0].link)
        assertEquals("https://image/2", items[1].imageUrl)
        assertEquals("标题", items[1].title)
        assertEquals("精彩推荐", items[2].title)
    }

    @Test fun absenceAndEmptyBannerProduceEmptyList() {
        assertTrue(mapPgcHomeBanners(JSONObject("""{"code":0,"data":{"modules":[{"type":"OTHER"}]}}""")).isEmpty())
        assertTrue(mapPgcHomeBanners(JSONObject("""{"code":0,"data":{"modules":[{"type":"BANNER","module_data":{"items":[]}}]}}""")).isEmpty())
    }

    @Test fun nonzeroCodeIsAnError() {
        val error = assertThrows(BiliException::class.java) {
            mapPgcHomeBanners(JSONObject("""{"code":-403,"message":"denied"}"""))
        }
        assertEquals(-403, error.code)
        assertEquals("denied", error.message)
    }
}
