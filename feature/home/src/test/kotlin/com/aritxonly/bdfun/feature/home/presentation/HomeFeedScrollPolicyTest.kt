package com.aritxonly.bdfun.feature.home.presentation

import com.aritxonly.bdfun.core.model.video.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFeedScrollPolicyTest {
    private fun video(id: Int) =
        VideoItem("BV$id", id.toLong(), "Title$id", "", "UP", "", 1, id.toLong(), 0, 1, 0)

    @Test
    fun emptyVisibleListReturnsMaxValue() {
        assertEquals(
            Int.MAX_VALUE,
            resolveLastVisibleVideoIndex(emptyList(), lastVisibleSlotIndex = 0, videos = listOf(video(1))),
        )
    }

    @Test
    fun skipsNonVideoBoundaryAndFooterKeysAndMapsToVideoIndex() {
        val videos = listOf(video(1), video(2), video(3))
        val index = resolveLastVisibleVideoIndex(
            visibleKeys = listOf("BV1", "refresh-boundary", "BV2", "footer"),
            lastVisibleSlotIndex = 3,
            videos = videos,
        )
        assertEquals(1, index)
    }

    @Test
    fun fallsBackToSlotIndexWhenKeyIsNotInVideos() {
        val videos = listOf(video(1), video(2))
        val index = resolveLastVisibleVideoIndex(
            visibleKeys = listOf("refresh-boundary", "footer"),
            lastVisibleSlotIndex = 5,
            videos = videos,
        )
        assertEquals(5, index)
    }
}
