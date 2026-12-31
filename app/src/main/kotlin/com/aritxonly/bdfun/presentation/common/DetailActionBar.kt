package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.material.TeakGlassRecipes
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val DetailActionBarShape = ContinuousCornerShape(23.dp)

@Composable
internal fun DetailActionBar(content: @Composable RowScope.() -> Unit) {
    val fineTuning = LocalTeakMaterialSpec.current.fineTuning
    val recipe = remember(fineTuning) { TeakGlassRecipes.floatingNavigation(fineTuning) }
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val barWidth = if (LocalConfiguration.current.screenWidthDp >= 380) 176.dp else 164.dp
    TeakGlassSurface(
        modifier = Modifier.width(barWidth).height(46.dp).systemMaterial(),
        shape = DetailActionBarShape, recipe = recipe, backdrop = LocalTeakBackdrop.current,
    ) {
        Row(
            Modifier.fillMaxSize().background(neoFloatingGlassVeil(isDark)).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}

@Composable
internal fun RowScope.DetailBarAction(
    label: String, value: String, selected: Boolean = false, enabled: Boolean = true,
    icon: @Composable (Color) -> Unit, onClick: () -> Unit,
) {
    val haptics = rememberTeakHaptics()
    val colors = MiuixTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onBackground
    val semanticLabel = if (value == label || value.isBlank()) label else "$label $value"
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .semantics { contentDescription = semanticLabel }
            .clickable(
                interactionSource = null, indication = null, enabled = enabled,
                onClickLabel = label, role = Role.Button,
            ) { haptics.tap(); onClick() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { icon(tint) }
        Text(value, color = tint, fontSize = 10.sp, lineHeight = 11.sp, maxLines = 1)
    }
}
