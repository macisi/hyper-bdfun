package com.aritxonly.teakui.adapter

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@ThemeImplementation
interface OverlayTopBarMaterialRenderer {
    @Composable
    fun BoxScope.OverlayTopBarMaterial(
        baseColor: Color?, dark: Boolean?,
        fallback: @Composable BoxScope.() -> Unit,
        content: @Composable BoxScope.() -> Unit,
    )
}
