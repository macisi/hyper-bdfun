package com.aritxonly.teakui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object OriginTextStyles {
    val title = TextStyle(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
    val compact = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
    val summary = TextStyle(fontSize = 14.sp, lineHeight = 19.sp)
    val button = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)

    internal fun applyTo(base: Typography) = base.copy(
        headlineLarge = title, titleLarge = compact, titleMedium = body,
        bodyLarge = body, bodyMedium = summary, labelLarge = button,
    )
}
