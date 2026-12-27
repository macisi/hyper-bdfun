package com.aritxonly.bdfun.navigation

import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoRoutesTest {
    private fun video(
        bvid: String,
        epId: Long = 0L,
        startPositionMs: Long = 0L,
        startPositionIsExplicit: Boolean = false,
    ) = VideoItem(
        bvid = bvid, aid = 42L, title = "title", cover = "cover", ownerName = "UP",
        ownerFace = "", ownerMid = 0L, play = 0L, danmaku = 0L, duration = 100, pubdate = 0L,
        extras = VideoItemExtras(
            recommendationEpisodeId = epId,
            startPositionMs = startPositionMs,
            startPositionIsExplicit = startPositionIsExplicit,
        ),
    )

    @Test
    fun `video route carries episode id from history snapshot`() {
        val pgc = video("ep9056657", epId = 9056657L)

        val route = videoRoute(pgc)

        assertEquals("ep9056657", route.bvid)
        assertEquals(9056657L, route.epId)
        assertEquals(pgc, route.snapshot)
        assertEquals(0L, route.seekMs)
    }

    @Test
    fun `video route recovers episode id from synthetic ep bvid`() {
        assertEquals(9056657L, videoRoute(video("ep9056657")).epId)
        assertEquals(9056657L, videoRoute(video("EP9056657")).epId)
        assertEquals(0L, videoRoute(video("BV1xx")).epId)
        assertEquals(0L, videoRoute(video("ep0")).epId)
    }

    @Test
    fun `video route preserves explicit seek and ordinary video`() {
        val route = videoRoute(
            video("BV1xx", startPositionMs = 12000L, startPositionIsExplicit = true),
            fromVideoPage = true,
        )

        assertEquals(12000L, route.seekMs)
        assertEquals(0L, route.epId)
        assertTrue(route.fromVideoPage)
    }
}
