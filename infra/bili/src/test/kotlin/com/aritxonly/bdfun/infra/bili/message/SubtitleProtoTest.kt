package com.aritxonly.bdfun.infra.bili.message

import com.aritxonly.bdfun.infra.bili.subtitleCodec
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleProtoTest {
    @Test fun dmViewReplyDecodesSubtitleFields() {
        val type = "bilibili.community.service.dm.v1.DmViewReply"
        val item = JSONObject().put("id", 12).put("lan", "ai-zh")
            .put("lan_doc", "中文").put("subtitle_url", "//sub/test").put("type", 1)
        val payload = JSONObject().put("subtitle", JSONObject().put("subtitles", JSONArray().put(item)))
        val decoded = subtitleCodec.decode(type, subtitleCodec.encode(type, payload))
            .getJSONObject("subtitle").getJSONArray("subtitles").getJSONObject(0)
        assertEquals("//sub/test", decoded.getString("subtitle_url"))
        assertEquals(1, decoded.getInt("type"))
    }
}
