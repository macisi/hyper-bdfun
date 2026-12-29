package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.model.library.HistoryItem
import org.junit.Assert.*
import org.junit.Test

class LibraryPresentationPoliciesTest {
    @Test fun searchDraftDoesNotCommitUntilSubmitAndSubmitReturnsUntrimmedText() {
        val h=LibrarySearchStateHolder(); h.changeDraft("  CAT  ")
        assertFalse(h.state.value.committed); assertEquals("  CAT  ",h.submit()); assertTrue(h.state.value.committed)
        h.changeDraft("dog"); assertFalse(h.state.value.submitted)
        h.clearInput(); assertEquals(LibrarySearchState(),h.state.value)
    }
    @Test fun historySelectionAndClearKeepOriginalSubmittedFlagRules() {
        val h=LibrarySearchStateHolder(); assertEquals("cat",h.chooseHistory("cat"))
        assertTrue(h.state.value.committed); h.clearHistoryDraft()
        assertTrue(h.state.value.submitted); assertFalse(h.state.value.committed)
        h.chooseHistory(" "); assertFalse(h.state.value.committed); assertNull(h.submit())
    }
    @Test fun historyProjectionRetainsOriginalQueueDefaultsAndCounts() {
        val history=HistoryItem(bvid="BV1",title="title",cover="cover",author="UP",viewedAt=456,progress=9,duration=100,
            metrics=com.aritxonly.bdfun.core.model.library.HistoryVideoMetrics(play=42, danmaku=7),
            source=com.aritxonly.bdfun.core.model.library.HistoryItemSource(aid=123,cid=345))
        val video=history.toVideoItem()
        assertEquals("BV1",video.bvid); assertEquals(123L,video.aid); assertEquals("UP",video.ownerName)
        assertEquals("",video.ownerFace); assertEquals(0L,video.ownerMid)
        assertEquals(42L,video.play); assertEquals(7L,video.danmaku); assertEquals(100,video.duration); assertEquals(456L,video.pubdate)
        assertEquals(345L, video.cid)
    }
    @Test fun pgcHistoryProjectionRetainsEpisodeId() {
        val history = HistoryItem(
            bvid = "ep9056657", title = "title", cover = "cover", author = "UP", viewedAt = 456,
            progress = 9, duration = 100,
            source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(
                aid = 123, cid = 345, business = "pgc", epId = 9056657L,
            ),
        )
        val video = history.toVideoItem()
        assertEquals("ep9056657", video.bvid)
        assertEquals(345L, video.cid)
        assertEquals(9056657L, video.recommendationEpisodeId)
    }
    @Test fun historyProjectionRetainsOwnerMidWhenPresent() {
        val history = HistoryItem(
            bvid = "BV2", title = "title", cover = "cover", author = "UP", viewedAt = 456,
            progress = 9, duration = 100,
            source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(ownerMid = 42L),
        )
        assertEquals(42L, history.toVideoItem().ownerMid)
    }
    @Test fun nonVideoHistoryCategoryAndExternalWebUrlResolution() {
        val live = HistoryItem("live:1", "", "", "", 0, 0, 0, source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(aid = 1, business = "live"))
        val articleList = HistoryItem("article-list:2", "", "", "", 0, 0, 0, source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(aid = 2, business = "article-list"))
        val article = HistoryItem("article:3", "", "", "", 0, 0, 0, source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(aid = 3, business = "article"))
        val opusWithUri = HistoryItem("opus:4", "", "", "", 0, 0, 0, source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(aid = 4, business = "opus", uri = "https://www.bilibili.com/opus/999"))
        assertEquals(HistoryCategory.Live, live.historyCategory())
        assertEquals(HistoryCategory.Article, articleList.historyCategory())
        assertEquals("https://www.bilibili.com/read/cv3", article.externalWebUrl())
        assertEquals("https://www.bilibili.com/read/readlist/rl2", articleList.externalWebUrl())
        assertEquals("https://www.bilibili.com/opus/999", opusWithUri.externalWebUrl())
        assertNull(live.externalWebUrl())
    }
}
