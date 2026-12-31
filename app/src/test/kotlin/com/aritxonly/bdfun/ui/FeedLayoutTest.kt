package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.feed.FeedAttachments
import com.aritxonly.bdfun.core.model.feed.FeedCounts
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor
import com.aritxonly.bdfun.core.model.feed.FeedRichText
import com.aritxonly.bdfun.core.model.video.VideoItem
import org.junit.Assert.*
import org.junit.Test

class FeedLayoutTest {
    @Test fun compactWindowsKeepAllAvailableSpace() {
        for (width in listOf(320f, 360f, 600f, 735f)) assertEquals(0f, dynamicSidebarWidth(width), 0f)
    }
    @Test fun tabletPortraitUsesTwoColumnsWithoutSidebar() {
        for (width in listOf(600f, 668f)) {
            assertEquals(0f, dynamicSidebarWidth(width), 0f)
            val available = (width - 16).toInt()
            val cells = boundedVideoCellSizes(available, 12, FeedCardMinWidth, FeedCardMaxWidth)
            assertEquals(2, cells.size)
            assertTrue(cells.all { it in FeedCardMinWidth..FeedCardMaxWidth })
        }
    }
    @Test fun foldableFitsTwoLanesBesideTheSidebar() {
        for (width in listOf(736f, 840f)) {
            val available = (width - dynamicSidebarWidth(width) - 16).toInt()
            val cells = boundedVideoCellSizes(available, 12, FeedCardMinWidth, FeedCardMaxWidth)
            assertEquals(2, cells.size)
            assertTrue(cells.all { it in FeedCardMinWidth..FeedCardMaxWidth })
            assertTrue(cells.sum() + 12 <= available)
        }
    }
    @Test fun largeWindowsAddLanesInsteadOfStretchingCards() {
        val width = 1920f
        val available = (width - dynamicSidebarWidth(width) - 16).toInt()
        val cells = boundedVideoCellSizes(available, 12, FeedCardMinWidth, FeedCardMaxWidth)
        assertTrue(cells.size > 2)
        assertTrue(cells.all { it in FeedCardMinWidth..FeedCardMaxWidth })
        assertTrue(cells.sum() + 12 * (cells.size - 1) <= available)
    }

    @Test fun redundantVideoCaptionMatchesOnlyPureDuplicateVideoPosts() {
        val video = VideoItem(
            bvid = "BV1xx",
            aid = 1L,
            title = "2026 年终总结 [doge]",
            cover = "",
            ownerName = "测试UP",
            ownerFace = "",
            ownerMid = 1L,
            play = 100L,
            danmaku = 5L,
            duration = 60,
            pubdate = 0L,
        )
        val author = FeedItemAuthor(name = "测试UP", face = "", mid = 1L)
        val duplicate = FeedItem(
            id = "1",
            author = author,
            time = "刚刚",
            text = "  2026\n年终总结 [doge]  ",
            images = emptyList(),
            video = video,
            counts = FeedCounts(like = 0, comment = 0, forward = 0),
        )
        assertTrue(isRedundantVideoCaption(duplicate))
        assertFalse(isRedundantVideoCaption(duplicate.copy(text = "附带一段评论：看这期")))
        assertFalse(isRedundantVideoCaption(duplicate.copy(images = listOf("https://a.jpg"))))
        assertFalse(isRedundantVideoCaption(duplicate.copy(attachments = FeedAttachments(title = "动态标题"))))
        assertFalse(isRedundantVideoCaption(duplicate.copy(richText = FeedRichText(mentions = mapOf("某人" to 1L)))))
        assertFalse(isRedundantVideoCaption(duplicate.copy(attachments = FeedAttachments(orig = duplicate))))
        // 转发块内部传入的原动态本身无 orig，应同样触发去重。
        val forwardedVideo = duplicate.copy(id = "orig-1")
        assertTrue(isRedundantVideoCaption(forwardedVideo))
    }
}
