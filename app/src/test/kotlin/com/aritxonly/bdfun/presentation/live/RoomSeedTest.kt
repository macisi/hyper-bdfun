package com.aritxonly.bdfun.ui

import org.junit.Assert.*
import org.junit.Test

class RoomSeedTest {
    @Test fun ignoresTransparentNeutralAndDarkPixels() {
        assertNull(roomSeed(intArrayOf(0x001122FF, -1, 0xFF000000.toInt(), 0xFF888888.toInt())))
    }

    @Test fun relatedShadesOutweighIsolatedAccent() {
        val pixels = intArrayOf(0xFF1133EE.toInt(), 0xFF1834E8.toInt(), 0xFFFF0000.toInt())
        assertEquals(0xFF1838E8.toInt(), roomSeed(pixels))
    }
}
