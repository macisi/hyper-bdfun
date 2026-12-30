package com.aritxonly.teakui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.adapter.segment.SegmentSelection
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun originSegmentSelection(fallback: SegmentSelection): SegmentSelection {
    if (LocalTeakThemeMode.current != ThemeMode.Origin) return fallback
    return primarySegmentSelection()
}

/** 顶部玻璃分段使用主色及配对文字；Color 的原生 Segment 沿用中性配色。 */
@Composable
internal fun chromeSegmentSelection(onSurface: Color): SegmentSelection = when (LocalTeakThemeMode.current) {
    ThemeMode.Hyper, ThemeMode.Origin -> primarySegmentSelection()
    else -> SegmentSelection.immersive(onSurface)
}

@Composable
private fun primarySegmentSelection(): SegmentSelection {
    val colors = MiuixTheme.colorScheme
    return SegmentSelection(colors.primary.copy(alpha = 1f), colors.onPrimary)
}
