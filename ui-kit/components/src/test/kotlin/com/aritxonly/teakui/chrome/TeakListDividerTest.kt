package com.aritxonly.teakui.chrome

import com.aritxonly.teakui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class TeakListDividerTest {
    @Test fun onlyOriginAndColorDrawFlatListDividers() {
        assertEquals(TeakListDividerStyle.Origin, teakListDividerStyle(ThemeMode.Origin))
        assertEquals(TeakListDividerStyle.Color, teakListDividerStyle(ThemeMode.Color))
        assertEquals(TeakListDividerStyle.None, teakListDividerStyle(ThemeMode.Hyper))
        assertEquals(TeakListDividerStyle.None, teakListDividerStyle(ThemeMode.Material3))
    }
}
