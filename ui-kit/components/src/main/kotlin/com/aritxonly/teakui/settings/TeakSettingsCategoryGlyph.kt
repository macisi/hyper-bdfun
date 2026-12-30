package com.aritxonly.teakui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.aritxonly.teakui.chrome.TeakContinuousCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.icons.AppGlyph

/** 分类图标使用行标题提供语义。Color 保留行首的对齐空间，直接以分类色绘制图形。 */
@Composable
fun TeakSettingsCategoryGlyph(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    when (LocalTeakThemeMode.current) {
        ThemeMode.Origin -> AppGlyph(icon, tint, modifier, size = 24.dp)
        ThemeMode.Color -> Box(modifier.padding(end = 16.dp).size(32.dp), contentAlignment = Alignment.Center) {
            AppGlyph(icon, tint, size = 24.dp)
        }
        else -> Box(modifier.padding(end = 16.dp).size(32.dp).background(tint, TeakContinuousCornerShape(9.dp)),
            contentAlignment = Alignment.Center) {
            AppGlyph(icon, Color.White, size = 23.dp)
        }
    }
}
