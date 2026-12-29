package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleMapperTest {
    @Test fun mapsAiZhAndNormalizesHttpAndProtocolRelativeUrls() {
        val json = JSONObject(
            """
            {
              "subtitle": {
                "subtitles": [
                  {
                    "id": "1",
                    "lan": "ai-zh",
                    "lan_doc": "中文（自动生成）",
                    "type": 1,
                    "ai_type": 0,
                    "subtitle_url": "http://aisubtitle.hdslb.com/bfs/ai_subtitle/test.json"
                  },
                  {
                    "id": "2",
                    "lan": "zh-CN",
                    "lan_doc": "中文（简体）",
                    "type": 0,
                    "ai_type": 0,
                    "subtitle_url": "//i0.hdslb.com/bfs/subtitle/cc.json"
                  }
                ]
              }
            }
            """.trimIndent(),
        )
        val tracks = mapSubtitleTracks(json)
        assertEquals(2, tracks.size)
        assertTrue(tracks[0].isAi)
        assertEquals("https://aisubtitle.hdslb.com/bfs/ai_subtitle/test.json", tracks[0].url)
        assertFalse(tracks[1].isAi)
        assertEquals("https://i0.hdslb.com/bfs/subtitle/cc.json", tracks[1].url)
    }

    @Test fun parsesSubtitleCuesAndEnforcesMinimumDuration() {
        val cues = mapSubtitleCues(
            """{"body":[{"from":1.0,"to":1.1,"content":" 第一句 "},{"from":2.0,"to":3.5,"content":"第二句"}]}""",
        )
        assertEquals(2, cues.size)
        assertEquals("第一句", cues[0].text)
        assertEquals(1300L, cues[0].toMs)
        assertEquals(3500L, cues[1].toMs)
    }
}
