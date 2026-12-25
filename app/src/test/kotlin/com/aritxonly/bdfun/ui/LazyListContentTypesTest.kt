package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.comment.CommentExtras
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.feed.FeedAttachments
import com.aritxonly.bdfun.core.model.feed.FeedCounts
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor
import com.aritxonly.bdfun.core.model.feed.FeedLiveRecommendation
import com.aritxonly.bdfun.core.model.message.ChatMessage
import com.aritxonly.bdfun.core.model.message.ChatMessageCard
import com.aritxonly.bdfun.core.model.message.SharedVideoInfo
import com.aritxonly.bdfun.core.model.video.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Test

class LazyListContentTypesTest {
    private val author = FeedItemAuthor(name = "up", face = "", mid = 1L)
    private val counts = FeedCounts(0, 0, 0)
    private val sampleVideo = VideoItem(
        bvid = "BV1xx", aid = 1L, title = "t", cover = "", ownerName = "up", ownerFace = "",
        ownerMid = 1L, play = 0L, danmaku = 0L, duration = 10, pubdate = 0L,
    )

    private fun baseFeed(
        images: List<String> = emptyList(),
        video: VideoItem? = null,
        attachments: FeedAttachments = FeedAttachments(),
    ) = FeedItem(
        id = "1", author = author, time = "", text = "hi", images = images,
        video = video, counts = counts, attachments = attachments,
    )

    @Test fun classifiesAllFeedItemVariants() {
        assertEquals("feed_video", feedItemContentType(baseFeed(video = sampleVideo)))
        assertEquals("feed_forward", feedItemContentType(baseFeed(attachments = FeedAttachments(orig = baseFeed()))))
        assertEquals(
            "feed_live",
            feedItemContentType(
                baseFeed(attachments = FeedAttachments(liveRecommendation = FeedLiveRecommendation(1L, "r", "", true, "游戏", "100"))),
            ),
        )
        assertEquals("feed_pgc", feedItemContentType(baseFeed(attachments = FeedAttachments(pgcSeasonId = 99L))))
        assertEquals("feed_images", feedItemContentType(baseFeed(images = listOf("https://i0.hdslb.com/1.jpg"))))
        assertEquals("feed_text", feedItemContentType(baseFeed()))
    }

    @Test fun classifiesAllCommentVariants() {
        val reply = CommentItem(2L, "r", "", "hi", 0, 0L, 1, 0, isUp = false, isTop = false)
        assertEquals(
            "comment_pic_replies",
            commentItemContentType(
                CommentItem(
                    1L, "u", "", "m", 0, 0L, 1, 1, isUp = false, isTop = false,
                    extras = CommentExtras(pictures = listOf("p"), previewReplies = listOf(reply)),
                ),
            ),
        )
        assertEquals(
            "comment_pic",
            commentItemContentType(
                CommentItem(
                    1L, "u", "", "m", 0, 0L, 1, 0, isUp = false, isTop = false,
                    extras = CommentExtras(pictures = listOf("p")),
                ),
            ),
        )
        assertEquals(
            "comment_replies",
            commentItemContentType(
                CommentItem(
                    1L, "u", "", "m", 0, 0L, 1, 1, isUp = false, isTop = false,
                    extras = CommentExtras(previewReplies = listOf(reply)),
                ),
            ),
        )
        assertEquals(
            "comment_text",
            commentItemContentType(CommentItem(1L, "u", "", "m", 0, 0L, 1, 0, isUp = false, isTop = false)),
        )
    }

    @Test fun classifiesAllChatMessageVariants() {
        assertEquals("chat_withdrawn", chatMessageContentType(ChatMessage(1L, 2L, 0L, "", withdrawn = true)))
        assertEquals(
            "chat_card",
            chatMessageContentType(ChatMessage(1L, 2L, 0L, "", card = ChatMessageCard(title = "card"))),
        )
        assertEquals(
            "chat_video",
            chatMessageContentType(ChatMessage(1L, 2L, 0L, "", sharedVideo = SharedVideoInfo("BV1", "t", "", 10L, 1L, "d"))),
        )
        assertEquals("chat_image", chatMessageContentType(ChatMessage(1L, 2L, 0L, "", imageUrl = "https://img")))
        assertEquals("chat_text_mine", chatMessageContentType(ChatMessage(1L, 2L, 0L, "ok", isMine = true)))
        assertEquals("chat_text_other", chatMessageContentType(ChatMessage(1L, 2L, 0L, "ok", isMine = false)))
    }
}
