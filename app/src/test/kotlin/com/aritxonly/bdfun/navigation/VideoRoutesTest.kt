package com.aritxonly.bdfun.navigation

import com.aritxonly.bdfun.core.common.biliAidToBvid
import com.aritxonly.bdfun.core.model.video.VideoDimension
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
            startPosition = com.aritxonly.bdfun.core.model.video.VideoStartPosition(startPositionMs, startPositionIsExplicit),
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
            openedFromPlayer = true,
        )

        assertEquals(12000L, route.seekMs)
        assertEquals(0L, route.epId)
        assertTrue(route.openedFromPlayer)
    }

    @Test
    fun `video route honors explicit episode and season overrides`() {
        val route = videoRoute(
            video("ep9056657", epId = 111L),
            epId = 9056657L,
            seasonId = 43161L,
        )

        assertEquals(9056657L, route.epId)
        assertEquals(43161L, route.seasonId)
    }

    @Test
    fun `video route explicit episode wins over placeholder bvid`() {
        assertEquals(7777L, videoRoute(video("ep9056657"), epId = 7777L).epId)
        assertEquals(9056657L, videoRoute(video("ep9056657")).epId)
    }

    @Test
    fun `video route carries comment target and overrides snapshot seek`() {
        val route = videoRoute(
            video("BV1xx", startPositionMs = 12000L, startPositionIsExplicit = true),
            commentRoot = 101L,
            commentTarget = 102L,
            seekMs = 3000L,
        )

        assertEquals(101L, route.commentRoot)
        assertEquals(102L, route.commentTarget)
        assertEquals(3000L, route.seekMs)
    }

    @Test
    fun `video route from bvid only restores episode id and optional fields`() {
        val placeholder = videoRoute("ep9056657", aid = 99L, seekMs = 2000L)

        assertEquals("ep9056657", placeholder.bvid)
        assertEquals(99L, placeholder.aid)
        assertEquals(9056657L, placeholder.epId)
        assertEquals(2000L, placeholder.seekMs)
        assertEquals(null, placeholder.snapshot)

        val ordinary = videoRoute("BV1xx")
        assertEquals(0L, ordinary.epId)
        assertEquals(0L, ordinary.seekMs)
    }

    @Test
    fun `video route supports comment navigation without snapshot`() {
        val route = videoRoute(
            "",
            aid = Long.MAX_VALUE,
            snapshot = null,
            commentRoot = 101L,
            commentTarget = 102L,
            seekMs = 3000L,
        )

        assertEquals(Long.MAX_VALUE, route.aid)
        assertEquals(101L, route.commentRoot)
        assertEquals(102L, route.commentTarget)
        assertEquals(3000L, route.seekMs)
    }

    @Test
    fun `commentVideoRoute converts 32-bit aid injects dimension and falls back rootRpid`() {
        val route = commentVideoRoute(
            aid = 170001L,
            bvid = "",
            title = "AV video",
            rootRpid = 0L,
            targetRpid = 888L,
            seekMs = 4500L,
            dimensionLookup = { VideoDimension(1920, 1080) },
        )

        val resolvedBvid = biliAidToBvid(170001L)
        assertEquals(resolvedBvid, route?.bvid)
        assertEquals(170001L, route?.aid)
        assertEquals(888L, route?.commentRoot)
        assertEquals(888L, route?.commentTarget)
        assertEquals(4500L, route?.seekMs)
        assertEquals(1920, route?.snapshot?.videoWidth)
        assertEquals(1080, route?.snapshot?.videoHeight)
    }

    @Test
    fun `commentVideoRoute keeps 64-bit aid without bvid and rejects invalid ids`() {
        val largeAid = Int.MAX_VALUE.toLong() + 100L
        val largeRoute = commentVideoRoute(
            aid = largeAid,
            bvid = "",
            title = "New AV",
            rootRpid = 10L,
            targetRpid = 20L,
        )
        assertEquals("", largeRoute?.bvid)
        assertEquals(largeAid, largeRoute?.aid)
        assertNull(largeRoute?.snapshot)
        assertEquals(10L, largeRoute?.commentRoot)

        assertNull(
            commentVideoRoute(
                aid = 0L,
                bvid = "  ",
                title = "",
                rootRpid = 0L,
                targetRpid = 0L,
            ),
        )
    }
}
