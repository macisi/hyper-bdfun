package com.aritxonly.teakui

import org.junit.Assert.assertEquals
import org.junit.Test

class TopBarMaterialProgressTest {
    @Test fun backgroundsShareTheSameClampedScrollProgress() {
        val inputs = listOf(null, -1f, 0f, .5f, 1f, 2f)
        val expected = listOf(null, 0f, 0f, .5f, 1f, 1f)
        for (theme in listOf(ThemeMode.Hyper, ThemeMode.Color, ThemeMode.Origin)) {
            assertEquals(expected, inputs.map(theme::topBarMaterialProgress))
        }
    }
}
