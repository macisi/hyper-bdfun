package com.aritxonly.bdfun.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class BiliIdsTest {
    @Test fun convertsValidAidsAndRejectsOutOfRange() {
        assertEquals("BV17x411w7KC", biliAidToBvid(170001L))
        assertEquals("", biliAidToBvid(0L))
        assertEquals("", biliAidToBvid(-5L))
        assertEquals("", biliAidToBvid(1L shl 51))
    }
}
