package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.bdfun.design.hyperDarkColors
import com.aritxonly.bdfun.design.hyperLightColors
import org.junit.Assert.assertEquals
import org.junit.Test

class HyperSettingsThemeTest {
    @Test fun settingsColorsPreserveActivePrimaryAndDisabledButtonTokens() {
        listOf(
            hyperLightColors(BdFunPalette.StyleHyperBlue),
            hyperDarkColors(BdFunPalette.StyleHyperBlue),
            hyperLightColors(BdFunPalette.StyleBiliPink),
            hyperDarkColors(BdFunPalette.StyleBiliPink),
        ).forEach { base ->
            val themed = hyperSettingsColors(base)
            assertEquals(base.primary, themed.primary)
            assertEquals(base.onPrimary, themed.onPrimary)
            assertEquals(base.primaryVariant, themed.primaryVariant)
            assertEquals(base.disabledPrimaryButton, themed.disabledPrimaryButton)
            assertEquals(base.disabledOnPrimaryButton, themed.disabledOnPrimaryButton)
            assertEquals(base.primaryContainer, themed.primaryContainer)
        }
    }
}
