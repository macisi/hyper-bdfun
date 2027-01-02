package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TopicLinkPolicyTest {
    @Test
    fun parsesMobileAndWebTopicUrlsWithOptionalName() {
        val mobile = parseTopicLink("https://m.bilibili.com/topic-detail?topic_id=1353747&topic_name=%E5%8F%AF%E7%81%B5")
        assertEquals(TopicLinkTarget(1353747L, "可灵"), mobile)

        val web = parseTopicLink("https://www.bilibili.com/v/topic/detail?topic_id=24680")
        assertEquals(TopicLinkTarget(24680L, ""), web)
    }

    @Test
    fun parsesAppSchemeAndEncodedBrowserWrapper() {
        assertEquals(TopicLinkTarget(1353747L, ""), parseTopicLink("bilibili://topic/1353747"))
        assertEquals(TopicLinkTarget(98765L, ""), parseTopicLink("bilibili://topic/?topic_id=98765"))
        assertEquals(
            TopicLinkTarget(112233L, ""),
            parseTopicLink("bilibili://browser/?url=https%3A%2F%2Fm.bilibili.com%2Ftopic-detail%3Ftopic_id%3D112233"),
        )
    }

    @Test
    fun rejectsInvalidOrUnrelatedUrls() {
        assertNull(parseTopicLink(""))
        assertNull(parseTopicLink("https://www.bilibili.com/video/BV1hE2azVEAQ"))
        assertNull(parseTopicLink("https://m.bilibili.com/topic-detail?topic_id=0"))
        assertNull(parseTopicLink("bilibili://topic/not-a-number"))
    }
}
