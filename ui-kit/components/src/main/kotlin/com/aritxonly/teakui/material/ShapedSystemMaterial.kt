package com.aritxonly.teakui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 让当前主题按这个轮廓取样、裁切和绘制材质，点击由调用方处理。 */
@OptIn(ThemeImplementation::class)
@Composable
fun Shape.systemMaterial(interactive: Boolean = false): Modifier =
    if (TeakUiStyle.isClassic) {
        Modifier.background(MiuixTheme.colorScheme.surfaceContainer, this)
    } else {
        LocalThemeAdapter.current.systemMaterialSurface(this, interactive)
    }
