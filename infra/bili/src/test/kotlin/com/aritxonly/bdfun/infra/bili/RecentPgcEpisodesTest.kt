package com.aritxonly.bdfun.infra.bili

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentPgcEpisodesTest {
    @Test fun isolatesAccountAndSeasonAndYieldsToSyncedOrExpiredCloudProgress() {
        var now = 0L
        val recent = RecentPgcEpisodes { now }
        recent.record(1, 10, 20)
        assertEquals(20L, recent.resolve(1, 10, 19))
        assertEquals(19L, recent.resolve(2, 10, 19))
        assertEquals(19L, recent.resolve(1, 11, 19))
        assertEquals(20L, recent.resolve(1, 10, 20))
        assertEquals(21L, recent.resolve(1, 10, 21))
        recent.record(1, 10, 22)
        now = 301_000_000_000L
        assertEquals(23L, recent.resolve(1, 10, 23))
    }
}
