package com.aritxonly.teakui.chrome

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class TeakListDividerStyle { None, Origin, Color }

internal fun teakListDividerStyle(mode: ThemeMode): TeakListDividerStyle = when (mode) {
    ThemeMode.Origin -> TeakListDividerStyle.Origin
    ThemeMode.Color -> TeakListDividerStyle.Color
    else -> TeakListDividerStyle.None
}

/**
 * Origin / Color 平铺列表的行间分割线；Hyper 保持原有卡片分组，不画线。
 * 缩进交给调用方，由具体列表自己的内容对齐决定。
 */
@Composable
fun TeakListDivider(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    horizontalInset: Dp = 0.dp,
) {
    if (!visible) return
    val lineModifier = modifier.padding(horizontal = horizontalInset)
    when (teakListDividerStyle(LocalTeakThemeMode.current)) {
        TeakListDividerStyle.Origin -> HorizontalDivider(
            modifier = lineModifier,
            thickness = Dp.Hairline,
            color = MiuixTheme.colorScheme.dividerLine,
        )
        TeakListDividerStyle.Color,
        TeakListDividerStyle.None -> Unit
    }
}
