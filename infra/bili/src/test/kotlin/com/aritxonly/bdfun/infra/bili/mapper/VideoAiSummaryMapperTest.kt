package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAiSummaryMapperTest {

    @Test
    fun mapsFullModelResultWithSummaryOutlineAndParts() {
        val payload = JSONObject(
            """
            {
              "code": 0,
              "model_result": {
                "result_type": 2,
                "summary": "  视频围绕 HyperOS 4 动画调度与功耗控制展开实测。 ",
                "outline": [
                  {
                    "title": "开箱与测试环境",
                    "timestamp": 12,
                    "part_outline": [
                      {"timestamp": 15, "content": "室温 25 度统一亮度"},
                      {"timestamp": 42, "content": "后台清零冷启动测试"},
                      {"timestamp": 50, "content": "   "}
                    ]
                  },
                  {
                    "title": "续航与发热结论",
                    "part_outline": [
                      {"timestamp": 180, "content": "五小时重度续航剩余 24%"}
                    ]
                  }
                ]
              }
            }
            """.trimIndent(),
        )

        val result = mapVideoAiSummary(payload)
        assertTrue(result.available)
        assertEquals("视频围绕 HyperOS 4 动画调度与功耗控制展开实测。", result.summary)
        assertEquals(2, result.sections.size)

        val first = result.sections[0]
        assertEquals("开箱与测试环境", first.title)
        assertEquals(12L, first.timestampSec)
        assertEquals(2, first.parts.size)
        assertEquals("室温 25 度统一亮度", first.parts[0].content)
        assertEquals(15L, first.parts[0].timestampSec)
        assertEquals("后台清零冷启动测试", first.parts[1].content)
        assertEquals(42L, first.parts[1].timestampSec)

        val second = result.sections[1]
        assertEquals("续航与发热结论", second.title)
        assertEquals(180L, second.timestampSec)
        assertEquals(1, second.parts.size)
        assertEquals("五小时重度续航剩余 24%", second.parts[0].content)
    }

    @Test
    fun returnsUnavailableWhenModelResultIsMissing() {
        val missing = JSONObject("""{"code": -1, "stid": "0"}""")
        val result = mapVideoAiSummary(missing)
        assertFalse(result.available)
        assertEquals("", result.summary)
        assertTrue(result.sections.isEmpty())
    }

    @Test
    fun returnsUnavailableOnEmptyPayloadOrBlankModelResult() {
        val emptyRoot = mapVideoAiSummary(JSONObject())
        assertFalse(emptyRoot.available)
        assertEquals("", emptyRoot.summary)
        assertTrue(emptyRoot.sections.isEmpty())

        val blankModel = mapVideoAiSummary(
            JSONObject(
                """
                {
                  "code": 0,
                  "model_result": {
                    "result_type": 0,
                    "summary": "   ",
                    "outline": [
                      {"title": " ", "part_outline": [{"timestamp": 10, "content": ""}]}
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        assertFalse(blankModel.available)
        assertEquals("", blankModel.summary)
        assertTrue(blankModel.sections.isEmpty())
    }
}
