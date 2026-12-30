package com.aritxonly.teakui

import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.hyper.HyperAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

@OptIn(ThemeImplementation::class)
class RegisteredThemesTest {
    @Test fun supportedModesSelectHyperAdapterOnly() {
        assertEquals(setOf(ThemeMode.Hyper), supportedModes)
        assertSame(HyperAdapter, registeredTheme(ThemeMode.Hyper).adapter)
    }

    @Test fun followUsesHyperAdapterForAllDevices() {
        for (manufacturer in listOf("OPPO", " onePLUS ", "realme", "vivo", " iQOO ", "Xiaomi", "unknown", "")) {
            assertEquals(ThemeMode.Hyper, deviceThemeMode(manufacturer))
            assertSame(HyperAdapter, registeredTheme(deviceThemeMode(manufacturer)).adapter)
        }
    }

    @Test fun nonHyperModesRemainUnavailable() {
        for (mode in listOf(ThemeMode.Material3, ThemeMode.Color, ThemeMode.Origin)) {
            val error = assertThrows(IllegalStateException::class.java) { registeredTheme(mode) }
            assertEquals("Unsupported theme: $mode", error.message)
        }
    }
}
