package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.Quality
import org.junit.Assert.*
import org.junit.Test

class AutomaticVideoQualitySelectorTest {
    private fun quality(id: Int) = Quality(id, "$id", 0, 0, "", "", "video-$id")
    private val ladder = listOf(127, 120, 116, 80, 64, 32, 16).map(::quality)

    @Test fun systemLinkSpeedCannotPromoteStartupBeyond720p() {
        for (kbps in listOf(0, 3_072, 24_576, 800_000)) {
            assertEquals(64, AutomaticVideoQualitySelector { kbps }.select(ladder)?.id)
        }
    }

    @Test fun weakLinkStartsAtLowerAvailableQuality() {
        assertEquals(32, AutomaticVideoQualitySelector { 1_536 }.select(ladder)?.id)
        assertEquals(16, AutomaticVideoQualitySelector { 1_535 }.select(ladder)?.id)
    }

    @Test fun honorsAvailableGradesAndUsesLowestWhenNoLowGradeExists() {
        val selector = AutomaticVideoQualitySelector { 0 }
        assertNull(selector.select(emptyList()))
        assertEquals(32, selector.select(listOf(quality(120), quality(32)))?.id)
        assertEquals(80, selector.select(listOf(quality(120), quality(80)))?.id)
        assertEquals(125, selector.select(listOf(quality(126), quality(125)))?.id)
    }

    @Test fun autoStaysLockedAcrossNetworkChangesAndReselectsForNewPart() {
        var kbps = 1_000
        val selector = AutomaticVideoQualitySelector { kbps }
        val (first, lock) = resolveSessionAutoQuality(selector, "bv:1", ladder, SessionAutoQualityLock())
        assertEquals(16, first?.id)
        kbps = 120_000
        val (replay, sameLock) = resolveSessionAutoQuality(selector, "bv:1", ladder, lock)
        assertEquals(16, replay?.id)
        assertSame(lock, sameLock)
        val (newPart, newLock) = resolveSessionAutoQuality(selector, "bv:2", ladder, lock)
        assertEquals(64, newPart?.id)
        assertEquals("bv:2", newLock.mediaKey)
    }

    @Test fun autoReselectsWhenLockedGradeVanishes() {
        val selector = AutomaticVideoQualitySelector { 0 }
        val (newTrack, lock) = resolveSessionAutoQuality(
            selector, "bv:2", listOf(quality(120), quality(32)), SessionAutoQualityLock("bv:2", 64),
        )
        assertEquals(32, newTrack?.id)
        assertEquals(32, lock.qualityId)
    }

    @Test fun manual4kIgnoresStartupCapAndMissingGradeChoosesLower() {
        assertEquals(120, selectManualVideoQuality(ladder, requestedId = 120)?.id)
        assertEquals(80, selectManualVideoQuality(listOf(quality(127), quality(80)), requestedId = 120)?.id)
        assertEquals(80, selectManualVideoQuality(listOf(quality(127), quality(80)), requestedId = 64)?.id)
    }
}
