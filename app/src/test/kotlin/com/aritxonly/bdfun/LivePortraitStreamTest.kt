package com.aritxonly.bdfun

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePortraitStreamTest {
    @Test fun decodedRatioWinsOverRoomHint() {
        assertTrue(isPortraitStream(0f, true))
        assertTrue(isPortraitStream(Float.NaN, true))
        assertTrue(isPortraitStream(9f / 16f, false))
        assertFalse(isPortraitStream(16f / 9f, true))
        assertFalse(isPortraitStream(1f, true))
    }
}
