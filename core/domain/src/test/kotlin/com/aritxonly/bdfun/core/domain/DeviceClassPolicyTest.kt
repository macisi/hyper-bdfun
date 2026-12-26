package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceClassPolicyTest {
    @Test fun compactPhonesAreNotTablets() {
        assertFalse(isTabletDevice(0))
        assertFalse(isTabletDevice(320))
        assertFalse(isTabletDevice(393))
        assertFalse(isTabletDevice(594))
    }

    @Test fun sw595AndAboveAreTablets() {
        assertTrue(isTabletDevice(595))
        assertTrue(isTabletDevice(599))
        assertTrue(isTabletDevice(600))
        assertTrue(isTabletDevice(840))
        assertTrue(isTabletDevice(1280))
    }

    @Test fun deviceSizeTierSplitsCompactAndLargeTablets() {
        assertEquals(DeviceSizeTier.Phone, resolveDeviceSizeTier(393))
        assertEquals(DeviceSizeTier.CompactTablet, resolveDeviceSizeTier(600))
        assertEquals(DeviceSizeTier.CompactTablet, resolveDeviceSizeTier(719))
        assertEquals(DeviceSizeTier.LargeTablet, resolveDeviceSizeTier(720))
        assertEquals(DeviceSizeTier.LargeTablet, resolveDeviceSizeTier(840))
    }

    @Test fun splitSidePaneWidthUses296MinForCompactTabletsAnd360ForLargeTablets() {
        assertEquals(296f, resolveSplitSidePaneWidthDp(940f, 600), 0.01f)
        assertEquals(300f, resolveSplitSidePaneWidthDp(1000f, 600), 0.01f)
        assertEquals(360f, resolveSplitSidePaneWidthDp(1000f, 720), 0.01f)
        assertEquals(384f, resolveSplitSidePaneWidthDp(1280f, 840), 0.01f)
    }
}
