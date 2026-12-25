package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.TeakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import com.aritxonly.teakui.TeakActionTopBar
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.material.TeakGlassRecipes
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MineTopAppBar(showSettings: Boolean, onSettings: () -> Unit) {
    val material = LocalTeakMaterialSpec.current
    val recipe = remember(material) { TeakGlassRecipes.floatingNavigation(material.fineTuning) }
    val haptics = rememberTeakHaptics()
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    TeakActionTopBar {
        // 只由采样层外的 MainMineChrome 调用，避免玻璃回读包含自身的主壳背景。
        if (showSettings) {
            TeakGlassIconButton(topBarTool = true, onClick = { haptics.tap(); onSettings() }, size = TeakChromeDefaults.currentTopBarButtonSize, recipe = recipe,
                backdrop = LocalTeakBackdrop.current, materialAlpha = 1f, materialAlphaProvider = null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(neoFloatingGlassVeil(isDark)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TeakIcons.Settings, "设置", tint = MiuixTheme.colorScheme.onSurfaceContainer,
                        modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize))
                }
            }
        }
    }
}
