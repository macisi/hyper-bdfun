package com.aritxonly.bdfun.feature.space.application

import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.library.HistoryItemSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpaceRecentHistoryTest {
    private fun entry(
        bvid: String = "BV1",
        cid: Long = 10L,
        epId: Long = 0L,
        business: String = "archive",
        progress: Int = 30,
        viewedAt: Long = 100L,
    ) = HistoryItem(
        bvid = bvid, title = "标题", cover = "", author = "UP",
        viewedAt = viewedAt, progress = progress, duration = 120,
        source = HistoryItemSource(aid = 1L, cid = cid, business = business, epId = epId, ownerMid = 7L),
    )

    @Test fun recentHistoryFiltersArchiveWithProgressAndMatchesOptionalCid() {
        val recent = SpaceRecentHistory(listOf(
            entry(bvid = "BV1", cid = 10L, progress = 20, viewedAt = 100L),
            entry(bvid = "BV1", cid = 10L, progress = 45, viewedAt = 200L),
            entry(bvid = "BV2", cid = 20L, progress = -1, viewedAt = 150L),
            entry(bvid = "BV3", cid = 30L, progress = 0, viewedAt = 300L),
            entry(bvid = "BV4", cid = 40L, epId = 99L, progress = 10, viewedAt = 300L),
            entry(bvid = "BV5", cid = 50L, business = "live", progress = 10, viewedAt = 300L),
        ))
        assertEquals(45, recent["BV1", 0L]?.progress)
        assertEquals(45, recent["BV1", 10L]?.progress)
        assertNull(recent["BV1", 11L])
        assertEquals(-1, recent["BV2", 20L]?.progress)
        assertNull(recent["BV3", 30L])
        assertNull(recent["BV4", 40L])
        assertNull(recent["BV5", 50L])
    }
}
