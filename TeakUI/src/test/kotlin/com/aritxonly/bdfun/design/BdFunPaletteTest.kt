package com.aritxonly.bdfun.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class BdFunPaletteTest {
    @Test fun palettePreservesBrandAndSurfaceColors() {
        assertEquals(Color(0xFFE64B3B), BdFunPalette.brand(0))
        assertEquals(Color(0xFFC93B2C), BdFunPalette.brandDeep(0))
        assertEquals(Color(0xFFE64B3B), BdFunPalette.brand(1))
        assertEquals(Color(0xFFC93B2C), BdFunPalette.brandDeep(1))
        assertEquals(BdFunPalette.brand(0), BdFunPalette.brand(9))
        val light = hyperLightColors(BdFunPalette.brand(0))
        val dark = hyperDarkColors(BdFunPalette.brand(0), BdFunPalette.brandDeep(0))
        assertEquals(Color(0xFF141414), light.primary)
        assertEquals(Color.White, light.onPrimary)
        assertEquals(Color(0xFFE8E8E8), light.secondaryVariant)
        assertEquals(Color(0xFF141414), light.onSecondaryVariant)
        assertEquals(Color(0xFFF3F3F3), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surfaceContainer)
        assertEquals(Color(0xFF000000), dark.background)
        assertEquals(Color(0xFFF5F5F5), dark.primary)
        assertEquals(Color(0xFF141414), dark.onPrimary)
        assertEquals(Color(0xFF363636), dark.secondaryVariant)
        assertEquals(Color(0xFFF5F5F5), dark.onSecondaryVariant)
        assertEquals(Color(0xFF242424), dark.surfaceContainer)
        assertEquals(Color(0xFF363636), dark.surfaceContainerHigh)
        assertEquals(Color(0xFF434343), dark.surfaceContainerHighest)
        assertEquals(light.surfaceContainer, appMaterialColors(false, BdFunPalette.brand(0), BdFunPalette.brandDeep(0)).surfaceContainer)
        assertEquals(Color(0xFF141414), appMaterialColors(true, BdFunPalette.brand(0), BdFunPalette.brandDeep(0)).onPrimary)
    }
}
