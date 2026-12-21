package com.aritxonly.bdfun.widget

import android.graphics.Bitmap
import android.graphics.Color
import com.aritxonly.bdfun.core.model.live.LiveChatKind
import com.aritxonly.bdfun.core.model.live.LiveChatMessage
import com.aritxonly.bdfun.ui.LiveSessionMuteStateHolder
import com.aritxonly.bdfun.ui.filterVisibleLiveMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class WidgetModelsTest {
    @Test fun liveAndResumeEntriesRoundTripJson() {
        val live = listOf(LiveFollowerWidgetEntry(101L, 202L, "主播A", "深夜歌回"))
        val decodedLive = WidgetModelCodec.decodeLiveEntries(WidgetModelCodec.encodeLiveEntries(live))
        assertEquals(live, decodedLive)

        val resume = listOf(ResumeWidgetEntry("BV1xx411c7mD", 999L, "测试视频", "UP主", 95, 300, true))
        val decodedResume = WidgetModelCodec.decodeResumeEntries(WidgetModelCodec.encodeResumeEntries(resume))
        assertEquals(resume, decodedResume)
        assertEquals("UP主 · 稍后再看 · 已看 01:35", formatResumeSubtitle(resume.first()))
    }

    @Test fun specialUpSnapshotTracksUnreadUpdateAndLiveState() {
        val cfg = SpecialUpWidgetConfig(widgetId = 12, mid = 5566L, name = "特别UP", face = "https://example.com/a.jpg")
        assertEquals(cfg, WidgetModelCodec.decodeSpecialUpConfig(WidgetModelCodec.encodeSpecialUpConfig(cfg)))

        val unread = SpecialUpSnapshot(
            mid = 5566L,
            name = "特别UP",
            latestBvid = "BV1new",
            latestAid = 123L,
            latestTitle = "新视频发布",
            seenBvid = "BV1old",
            liveRoomId = 888L,
            liveTitle = "开播啦",
            updatedAtMs = 1700000000000L,
            faceUrl = "https://i0.hdslb.com/bfs/face/test.jpg",
            latestCoverUrl = "https://i0.hdslb.com/bfs/archive/cover.jpg",
        )
        assertEquals(unread, WidgetModelCodec.decodeSpecialUpSnapshot(WidgetModelCodec.encodeSpecialUpSnapshot(unread)))
        assertTrue(unread.hasUnreadUpdate)
        assertTrue(unread.isLive)

        val read = unread.copy(seenBvid = "BV1new", liveRoomId = 0L)
        assertFalse(read.hasUnreadUpdate)
        assertFalse(read.isLive)
    }

    @Test fun imageCacheShapesCircleAvatarAndRoundedCover() {
        val source = Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        val avatar = WidgetImageCache.cropCircleAvatar(source, sizePx = 96)
        assertEquals(96, avatar.width)
        assertEquals(96, avatar.height)
        assertEquals(Bitmap.Config.ARGB_8888, avatar.config)

        val cover = WidgetImageCache.cropRoundedCover(source, widthPx = 288, heightPx = 162, radiusPx = 22f)
        assertEquals(288, cover.width)
        assertEquals(162, cover.height)
        assertEquals(Bitmap.Config.ARGB_8888, cover.config)
    }

    @Test fun liveChatFilterRespectsSessionMutesAndNoiseDefaults() {
        val mutes = LiveSessionMuteStateHolder()
        val messages = listOf(
            LiveChatMessage(1L, LiveChatKind.SYSTEM, "", "小明 进入直播间"),
            LiveChatMessage(2L, LiveChatKind.GIFT, "小花", "送出 1 个小心心"),
            LiveChatMessage(3L, LiveChatKind.DANMAKU, "刷屏怪", "正常聊天"),
            LiveChatMessage(4L, LiveChatKind.DANMAKU, "正常观众", "包含违禁词的消息"),
            LiveChatMessage(5L, LiveChatKind.DANMAKU, "好心人", "支持主播"),
        )
        // 默认降噪关闭：全部保留
        assertEquals(5, filterVisibleLiveMessages(messages, blockEnter = false, blockGift = false, mute = mutes).size)

        // 开启降噪与本场屏蔽
        mutes.muteUser("刷屏怪")
        mutes.muteKeyword("违禁词")
        val filtered = filterVisibleLiveMessages(messages, blockEnter = true, blockGift = true, mute = mutes)
        assertEquals(listOf("支持主播"), filtered.map { it.text })
    }
}
