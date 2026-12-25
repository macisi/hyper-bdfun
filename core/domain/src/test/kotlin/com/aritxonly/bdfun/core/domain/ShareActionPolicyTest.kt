package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareActionPolicyTest {
    @Test
    fun extractsUrlAndBvidFromStandardVideoShareText() {
        val parsed = parseShareTargets("超丝滑播放器评测 https://www.bilibili.com/video/BV1xx411c7mD?p=1")
        assertEquals("https://www.bilibili.com/video/BV1xx411c7mD?p=1", parsed.url)
        assertEquals("BV1xx411c7mD", parsed.bvid)
    }

    @Test
    fun stripsTrailingPunctuationFromShortUrl() {
        val parsed = parseShareTargets("快来看这个视频 https://b23.tv/abc123。")
        assertEquals("https://b23.tv/abc123", parsed.url)
        assertNull(parsed.bvid)
    }

    @Test
    fun returnsNullTargetsForPlainOrBlankText() {
        val plain = parseShareTargets("一条没有链接的普通评论文本")
        assertNull(plain.url)
        assertNull(plain.bvid)

        val blank = parseShareTargets("   ")
        assertNull(blank.url)
        assertNull(blank.bvid)
    }
}
