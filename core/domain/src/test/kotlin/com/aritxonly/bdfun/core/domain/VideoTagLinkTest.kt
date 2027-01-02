package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoTagLinkTest {
    @Test
    fun bgmTagHandlesCaseAndPrefixTrimming() {
        val valid = VideoTag(id = 0L, name = "  发现《热き决闘者たち》 ", type = "BGM", musicId = "MA421284382091773576")
        val missingId = VideoTag(id = 0L, name = "发现《无ID》", type = "bgm", musicId = "  ")
        val normal = VideoTag(id = 499L, name = "音乐", type = "old_channel")

        assertTrue(valid.isBgmTag())
        assertEquals("《热き决闘者たち》", valid.displayTitle())
        assertFalse(missingId.isBgmTag())
        assertFalse(normal.isBgmTag())
    }

    @Test
    fun topicTagParsesPlainEncodedAndMultipleTopicIds() {
        val fromJump = VideoTag(
            id = 99L,
            name = "来可灵开番了",
            type = "topic",
            jumpUrl = "https://m.bilibili.com/topic-detail?topic_id=1353747&topic_name=%E6%9D%A5",
        )
        val encoded = VideoTag(
            id = 99L,
            name = "编码话题",
            type = "TOPIC",
            jumpUrl = "bilibili://browser/?url=https%3A%2F%2Fm.bilibili.com%2Ftopic-detail%3Ftopic_id%3D24680%26x%3D1",
        )
        val multiple = VideoTag(
            id = 99L,
            name = "多参数",
            type = "topic",
            jumpUrl = "https://m.bilibili.com/topic-detail?topic_id=0&topic_id=54321",
        )
        val fallback = VideoTag(id = 888L, name = "AI剧情大片", type = "topic", jumpUrl = "")
        val invalid = VideoTag(id = 0L, name = "空话题", type = "topic", jumpUrl = "")
        val channel = VideoTag(id = 1353747L, name = "游戏王", type = "old_channel")

        assertTrue(fromJump.isTopicTag())
        assertEquals(1353747L, fromJump.resolvedTopicId())
        assertEquals(24680L, encoded.resolvedTopicId())
        assertEquals(54321L, multiple.resolvedTopicId())
        assertEquals(888L, fallback.resolvedTopicId())
        assertFalse(invalid.isTopicTag())
        assertEquals(0L, channel.resolvedTopicId())
    }

    @Test
    fun parseHexColorArgbOrNullHandlesValidAndInvalidInputs() {
        assertEquals(0xFF3E2830.toInt(), parseHexColorArgbOrNull("#3e2830"))
        assertEquals(0xFF6188FF.toInt(), parseHexColorArgbOrNull(" 6188FF "))
        assertEquals(0x80112233.toInt(), parseHexColorArgbOrNull("#80112233"))
        assertNull(parseHexColorArgbOrNull("null"))
        assertNull(parseHexColorArgbOrNull("#123"))
        assertNull(parseHexColorArgbOrNull(""))
    }
}
