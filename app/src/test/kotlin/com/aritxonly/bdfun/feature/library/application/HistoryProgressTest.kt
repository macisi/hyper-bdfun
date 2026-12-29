package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.library.HistoryItemSource
import org.junit.Assert.*
import org.junit.Test

class HistoryProgressTest {
    private fun entry(progress: Int, duration: Int) = HistoryItem("BV1", "", "", "", 0, progress, duration)
    @Test fun displaysSecondsAndClampsCompletedVideo() {
        assertEquals(HistoryProgress(0.225f, "02:15/10:00"), entry(135, 600).historyProgress())
        assertEquals(HistoryProgress(1f, "10:00/10:00"), entry(-1, 600).historyProgress())
        assertEquals(HistoryProgress(1f, "10:00/10:00"), entry(900, 600).historyProgress())
    }
    @Test fun unknownDurationHasNoFractionAndUsesPlaceholder() {
        assertEquals(HistoryProgress(null, "02:15/--:--"), entry(135, 0).historyProgress())
        assertEquals(HistoryProgress(null, "--:--/--:--"), entry(-1, 0).historyProgress())
    }
    @Test fun nonVideoItemsShowStatusBadgeInsteadOfDuration() {
        val liveOn = HistoryItem("live:1", "", "", "", 0, 0, 0, source = HistoryItemSource(aid = 1, business = "live", liveStatus = 1))
        val liveOff = HistoryItem("live:2", "", "", "", 0, 0, 0, source = HistoryItemSource(aid = 2, business = "live", liveStatus = 0))
        val liveBadge = HistoryItem("live:3", "", "", "", 0, 0, 0, source = HistoryItemSource(aid = 3, business = "live", badge = "回放", liveStatus = 0))
        val article = HistoryItem("article:4", "", "", "", 0, 0, 0, source = HistoryItemSource(aid = 4, business = "article"))
        assertEquals(HistoryProgress(null, "直播中"), liveOn.historyProgress())
        assertEquals(HistoryProgress(null, "未开播"), liveOff.historyProgress())
        assertEquals(HistoryProgress(null, "回放"), liveBadge.historyProgress())
        assertEquals(HistoryProgress(null, "专栏"), article.historyProgress())
    }
}
