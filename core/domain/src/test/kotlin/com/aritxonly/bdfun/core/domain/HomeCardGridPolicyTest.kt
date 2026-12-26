package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeCardGridPolicyTest {
    @Test fun phonesAlwaysUseOneColumnEvenInLandscape() {
        // 直板机竖屏（1220x2656 @420dpi 约 465x1011dp）。
        assertEquals(1, homeLargeCardColumns(465f, 1011f, 465))
        // 直板机被系统强制横屏时仍是一列，不能因为窗口变宽铺多列。
        assertEquals(1, homeLargeCardColumns(1011f, 465f, 465))
        // 低于 595dp 的设备仍按手机处理。
        assertEquals(1, homeLargeCardColumns(1011f, 465f, 594))
    }

    @Test fun portraitTabletsUseTwoColumnsWhenWideEnoughAndOneWhenNarrow() {
        // K Pad 竖屏（>=560dp）和大平板竖屏改为两列，避免大卡拉成过高的单栏。
        assertEquals(2, homeLargeCardColumns(588f, 940f, 600))
        assertEquals(2, homeLargeCardColumns(800f, 1280f, 800))
        assertEquals(2, homeLargeCardColumns(1024f, 1366f, 1024))
        // 竖屏分屏窄窗（<560dp）回落单列。
        assertEquals(1, homeLargeCardColumns(420f, 940f, 600))
    }

    @Test fun mediumTabletsUseTwoColumnsInLandscape() {
        // sw595 是中型设备的下边界。
        assertEquals(2, homeLargeCardColumns(1024f, 600f, 595))
        assertEquals(2, homeLargeCardColumns(1024f, 600f, 600))
        assertEquals(2, homeLargeCardColumns(1600f, 900f, 719))
    }

    @Test fun largeTabletsUseFourColumnsInLandscape() {
        // sw720 是大型设备的下边界；sw777dp 是 11 寸平板实际值。
        assertEquals(4, homeLargeCardColumns(1366f, 1024f, 720))
        assertEquals(4, homeLargeCardColumns(1164f, 777f, 777))
        assertEquals(4, homeLargeCardColumns(2560f, 1600f, 1280))
    }
}
