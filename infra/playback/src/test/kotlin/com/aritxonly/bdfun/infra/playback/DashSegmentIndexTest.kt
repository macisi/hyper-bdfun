package com.aritxonly.bdfun.infra.playback

import com.aritxonly.bdfun.core.application.PlaybackDashTrackResource
import java.nio.ByteBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashSegmentIndexTest {
    @Test fun comparesEveryRationalBoundaryAcrossIndexVersions() {
        val baseline = parse(sidx(1_000, 2_000, timescale = 1_000, earliest = 100))!!
        val equivalent = parse(sidx(90_000, 180_000, timescale = 90_000, earliest = 9_000, version1 = true))!!
        val differentMiddle = parse(sidx(89_999, 180_001, timescale = 90_000, earliest = 9_000))!!
        val differentStart = parse(sidx(90_000, 180_000, timescale = 90_000, earliest = 8_999))!!

        assertTrue(baseline.hasSameBoundaries(equivalent))
        assertFalse(baseline.hasSameBoundaries(differentMiddle))
        assertFalse(baseline.hasSameBoundaries(differentStart))
        val subMicrosecond = parse(sidx(1_001, 999, timescale = 1_000_000_000))!!
        val wholeMicrosecond = parse(sidx(1_000, 1_000, timescale = 1_000_000_000))!!
        assertFalse(subMicrosecond.hasSameBoundaries(wholeMicrosecond))
    }

    @Test fun rejectsDependentNestedAndOffsetReferences() {
        assertNotNull(parse(sidx(1_000)))
        assertNull(parse(sidx(1_000, referenceSize = 0x80000010.toInt())))
        assertNull(parse(sidx(1_000, sap = 0x10000000)))
        assertNull(parse(sidx(1_000, sap = 0x80000000.toInt())))
        assertNull(parse(sidx(1_000, sap = 0x90000001.toInt())))
        assertNull(parse(sidx(1_000, sap = 0xA0000000.toInt())))
        assertNull(parse(sidx(1_000, mediaOffset = 0), minimumMediaGap = 8))
        assertNotNull(parse(sidx(1_000, mediaOffset = 8), minimumMediaGap = 8))
    }

    @Test fun rejectsIncompleteAmbiguousAndOverflowingIndexes() {
        val complete = sidx(1_000)
        assertNull(parse(complete.copyOf(complete.size - 1)))
        assertNull(parse(complete + complete))
        assertNull(parse(sidx(1_000, timescale = 0)))
        assertNull(parse(sidx(0)))
        assertNull(parse(sidx(1_000, version1 = true, earliest = Long.MAX_VALUE)))
        assertNull(parse(sidx(1_000, version1 = true, mediaOffset = Long.MAX_VALUE)))
    }

    private fun parse(bytes: ByteArray, minimumMediaGap: Int = 0): DashSegmentIndex? {
        val indexStart = 8L
        val mediaStart = indexStart + bytes.size
        return parseDashSegmentIndex(
            bytes, PlaybackDashTrackResource("https://example.invalid/video.m4s", indexStart, mediaStart - 1, mediaStart + minimumMediaGap),
        )
    }
}

internal fun sidx(
    vararg durations: Int,
    timescale: Int = 1_000,
    earliest: Long = 0L,
    version1: Boolean = false,
    referenceSize: Int = 4096,
    sap: Int = 0x90000000.toInt(),
    mediaOffset: Long = 0L,
): ByteArray {
    val size = (if (version1) 40 else 32) + durations.size * 12
    return ByteBuffer.allocate(size).apply {
        putInt(size)
        putInt(0x73696478)
        putInt(if (version1) 1 shl 24 else 0)
        putInt(1)
        putInt(timescale)
        if (version1) {
            putLong(earliest)
            putLong(mediaOffset)
        } else {
            putInt(earliest.toInt())
            putInt(mediaOffset.toInt())
        }
        putShort(0)
        putShort(durations.size.toShort())
        for (duration in durations) {
            putInt(referenceSize)
            putInt(duration)
            putInt(sap)
        }
    }.array()
}
