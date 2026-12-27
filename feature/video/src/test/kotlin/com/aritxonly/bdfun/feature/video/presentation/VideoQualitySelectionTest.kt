package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoQualitySelectionTest {
    private val quality720 = Quality(64, "720P", 1280, 720, "30", "avc", "720.m4s")
    private val info = PlayInfo(listOf(quality720), "audio.m4s", null, 1_000L, listOf(64))

    @Test
    fun automaticSelectionShowsCurrentQualityOnlyWhenConfirmed() {
        val media = media(requested = 0)
        val waiting = videoQualitySelection(media, confirmedId = null, viewerVip = false)
        val confirmed = videoQualitySelection(media, confirmedId = 64, viewerVip = false)

        assertEquals(0, confirmed.selectedId)
        assertEquals("自动", confirmed.selectedLabel)
        assertNull(waiting.rows.first().description)
        assertEquals("当前 720P", confirmed.rows.first().description)
    }

    @Test
    fun fallbackKeepsRequestedSelectionAndExplainsMissingSource() {
        val selection = videoQualitySelection(media(requested = 120), confirmedId = 64, viewerVip = false)
        val selectedRow = selection.rows.single { it.id == selection.selectedId }

        assertEquals("4K", selection.selectedLabel)
        assertTrue(selectedRow.unavailable)
        assertEquals("当前 720P · 本视频暂无此画质", selectedRow.description)
    }

    @Test
    fun aPendingPlayInfoRequestDoesNotClaimTheGradeIsMissing() {
        val waiting = videoQualitySelection(media(requested = 120).copy(info = null), confirmedId = null, viewerVip = false)
        val selectedRow = waiting.rows.single { it.id == waiting.selectedId }

        assertEquals("4K", selectedRow.label)
        assertNull(selectedRow.description)
    }

    private fun media(requested: Int) = VideoMediaInput(
        bvid = "one", info = info, quality = quality720, autoQuality = requested == 0,
        cover = "", title = "", author = "", danmaku = emptyList(), requestedQualityId = requested,
    )
}
