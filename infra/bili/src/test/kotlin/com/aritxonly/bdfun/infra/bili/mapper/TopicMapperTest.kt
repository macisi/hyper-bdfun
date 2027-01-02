package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicMapperTest {
    @Test
    fun mapsTopicTopDetailsWithNullBackColorFallback() {
        val data = JSONObject(
            """
            {
              "top_details": {
                "topic_item": {
                  "id": 1353747,
                  "name": "来可灵开番了",
                  "view": 36252181,
                  "discuss": 83862,
                  "fav": 39,
                  "like": 21,
                  "share": 15,
                  "dynamics": 700,
                  "back_color": null,
                  "description": "可灵AI动画百万挑战赛正式启动！",
                  "share_url": null,
                  "jump_url": "https://m.bilibili.com/topic-detail?topic_id=1353747"
                },
                "topic_creator": {
                  "uid": 32708462,
                  "name": "不动的ACG大图书馆",
                  "face": "http://i2.hdslb.com/bfs/face/4a7f.jpg"
                },
                "head_img_url": "http://i0.hdslb.com/bfs/archive/7926.jpg",
                "head_img_backcolor": "#6188FF"
              }
            }
            """.trimIndent(),
        )
        val detail = mapTopicDetail(1353747L, data)
        assertEquals(1353747L, detail.id)
        assertEquals("#6188FF", detail.backColorHex)
        assertEquals("https://m.bilibili.com/topic-detail?topic_id=1353747", detail.shareUrl)
        assertNotNull(detail.creator)
        assertTrue(detail.creator!!.face.startsWith("https://"))
    }

    @Test
    fun mapsTopicFeedPageAndDisablesHasMoreWhenOffsetIsNullOrBlank() {
        val data = JSONObject(
            """
            {
              "related_topics": {
                "topic_items": [
                  { "id": 999, "name": "相关话题A", "jump_url": "https://m.bilibili.com/topic-detail?topic_id=999" },
                  { "id": 999, "name": "重复跳过" }
                ]
              },
              "topic_card_list": {
                "has_more": true,
                "offset": null,
                "items": [
                  {
                    "topic_type": "DYNAMIC",
                    "dynamic_card_item": {
                      "id_str": "1285405032223604742",
                      "type": "DYNAMIC_TYPE_WORD",
                      "basic": { "comment_id_str": "1285405032223604742", "comment_type": 17 },
                      "modules": {
                        "module_author": { "mid": 32708462, "name": "测试UP", "face": "https://i0.hdslb.com/a.jpg", "pub_time": "2小时前" },
                        "module_dynamic": { "desc": { "text": "话题动态正文" } },
                        "module_stat": { "like": { "count": 12 }, "comment": { "count": 3 }, "forward": { "count": 1 } }
                      }
                    }
                  },
                  { "topic_type": "FOLD", "dynamic_card_item": null }
                ]
              }
            }
            """.trimIndent(),
        )
        val page = mapTopicFeedPage(data)
        assertFalse(page.hasMore)
        assertEquals("", page.offset)
        assertEquals(1, page.items.size)
        assertEquals("1285405032223604742", page.items[0].id)
        assertEquals(1, page.relatedTopics.size)
        assertEquals(999L, page.relatedTopics[0].id)
        assertEquals("相关话题A", page.relatedTopics[0].name)
    }
}
