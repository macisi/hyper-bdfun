package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoActivityPageStateTest {
    private fun video(bvid: String, epId: Long = 0L) = VideoItem(
        bvid = bvid, aid = 42L, title = "title", cover = "cover", ownerName = "UP",
        ownerFace = "", ownerMid = 0L, play = 0L, danmaku = 0L, duration = 100, pubdate = 0L,
        extras = VideoItemExtras(recommendationEpisodeId = epId),
    )

    @Test
    fun `route episode id wins when present`() {
        assertEquals(9056657L, resolveVideoEpisodeId(9056657L, video("BV1xx", epId = 123L)))
    }

    @Test
    fun `snapshot episode id covers older launches without route episode`() {
        assertEquals(9056657L, resolveVideoEpisodeId(0L, video("ep9056657", epId = 9056657L)))
    }

    @Test
    fun `synthetic ep bvid covers missing snapshot episode`() {
        assertEquals(9056657L, resolveVideoEpisodeId(0L, video("ep9056657")))
    }

    @Test
    fun `ordinary video stays non episode`() {
        assertEquals(0L, resolveVideoEpisodeId(0L, video("BV1xx")))
    }
}
