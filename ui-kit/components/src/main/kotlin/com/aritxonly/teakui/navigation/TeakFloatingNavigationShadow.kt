package com.aritxonly.teakui.navigation

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.aritxonly.teakui.material.teakGlassShadow

@androidx.compose.runtime.Composable
fun Modifier.teakFloatingNavigationShadow(
    shape: Shape,
    isDark: Boolean,
): Modifier {
    return teakGlassShadow(
        shape = shape,
        isDark = isDark,
    )
}
