package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class FeedTopicAndPlaceholderTest {
    @Test
    fun parsesModuleTopicRichTextTopicLinksAndStripsPicturePlaceholder() {
        val raw = JSONObject(
            """
            {
              "id_str": "1285405032223604742",
              "type": "DYNAMIC_TYPE_ARTICLE",
              "basic": { "comment_id_str": "54542881", "comment_type": 12 },
              "modules": {
                "module_tag": { "text": "置顶" },
                "module_author": { "mid": 32708462, "name": "测试UP", "face": "https://i0.hdslb.com/a.jpg", "pub_time": "2小时前" },
                "module_dynamic": {
                  "topic": {
                    "id": 1353747,
                    "name": "来可灵开番了",
                    "jump_url": "https://m.bilibili.com/topic-detail?topic_id=1353747"
                  },
                  "major": {
                    "type": "MAJOR_TYPE_OPUS",
                    "opus": {
                      "pics": [ { "url": "http://i0.hdslb.com/pic.jpg", "width": 800, "height": 450 } ],
                      "summary": {
                        "text": "[图片]\n参加 #来可灵开番了# 活动",
                        "rich_text_nodes": [
                          { "type": "RICH_TEXT_NODE_TYPE_TOPIC", "text": "#来可灵开番了#", "rid": 1353747 }
                        ]
                      }
                    }
                  }
                }
              }
            }
            """.trimIndent(),
        )
        val item = parseFeedItem(raw)
        assertNotNull(item)
        item!!
        assertEquals("置顶", item.moduleTag)
        assertEquals(1353747L, item.topic?.id)
        assertEquals("来可灵开番了", item.topic?.name)
        assertEquals(1353747L, item.topicLinks["来可灵开番了"])
        assertFalse(item.text.startsWith("[图片]"))
        assertEquals("参加 #来可灵开番了# 活动", item.text)
    }
}
