@file:OptIn(ThemeImplementation::class)
package com.aritxonly.teakui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.aritxonly.teakui.adapter.*

@Immutable
data class TeakColors(val accent: Color, val surface: Color, val content: Color, val secondaryContent: Color)

object TeakUI {
    val colors: TeakColors @Composable get() = LocalThemeAdapter.current.colors
    val body: TextStyle @Composable get() = LocalThemeAdapter.current.body
}

