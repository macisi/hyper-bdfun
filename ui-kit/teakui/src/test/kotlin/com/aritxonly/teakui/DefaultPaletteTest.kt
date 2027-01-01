package com.aritxonly.teakui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultPaletteTest {
    @Test fun pageAndSectionMatchBdFunInBothThemes() {
        val light = hyperLightColors()
        val dark = hyperDarkColors()
        assertEquals(Color(0xFFF3F3F3), light.background)
        assertEquals(Color.White, light.surfaceContainer)
        assertEquals(Color.Black, dark.background)
        assertEquals(Color(0xFF242424), dark.surfaceContainer)
        assertEquals(Color(0xFF363636), dark.surfaceContainerHigh)
        assertEquals(Color(0xFF434343), dark.surfaceContainerHighest)
        for ((night, colors) in listOf(false to light, true to dark)) {
            val material = appMaterialColors(night, colors)
            assertEquals(colors.primary, material.primary)
            assertEquals(colors.background, material.background)
            assertEquals(colors.surfaceContainer, material.surfaceContainer)
            assertEquals(colors.surfaceContainerHigh, material.surfaceContainerHigh)
            assertEquals(colors.surfaceContainerHighest, material.surfaceContainerHighest)
        }
        assertEquals(Color(0xFF3482FF), hyperLightColors().primary)
    }
}
