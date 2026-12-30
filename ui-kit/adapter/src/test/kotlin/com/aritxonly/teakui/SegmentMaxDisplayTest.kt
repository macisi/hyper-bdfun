package com.aritxonly.teakui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SegmentMaxDisplayTest {
    private val action = TeakBarAction("test", ImageVector.Builder("icon", 24.dp, 24.dp, 24f, 24f).build()) {}
    private val header = TeakHeaderSegments(listOf("任务", "习惯"), 0, {}, action, action)

    @Test fun acceptsOddLimitsAndDefaultsToShowingBothLabels() {
        assertEquals(2, minOf(header.maxDisplay.count, header.labels.size))
        for (limit in listOf(SegmentMaxDisplay.One, SegmentMaxDisplay.Three, SegmentMaxDisplay.Five)) {
            assertEquals(limit, header.copy(maxDisplay = limit).maxDisplay)
        }
    }

    @Test fun convertsOddIntegersAndRejectsInvalidRuntimeValues() {
        for (n in listOf(1, 3, 7, Int.MAX_VALUE)) assertEquals(n, n.toSegmentMaxDisplayNumber().count)
        for (n in listOf(Int.MIN_VALUE, -3, 0, 2, Int.MAX_VALUE - 1)) {
            assertThrows(IllegalArgumentException::class.java) { n.toSegmentMaxDisplayNumber() }
        }
    }

    @Test fun centeredViewportAlwaysHasAnOddSize() {
        assertEquals(SegmentMaxDisplay.One, SegmentMaxDisplay.centered(0))
        assertEquals(7, SegmentMaxDisplay.centered(3).count)
        assertEquals(Int.MAX_VALUE, SegmentMaxDisplay.centered(Int.MAX_VALUE / 2).count)
        for (invalid in listOf(-1, Int.MAX_VALUE / 2 + 1)) {
            assertThrows(IllegalArgumentException::class.java) { SegmentMaxDisplay.centered(invalid) }
        }
    }
}
