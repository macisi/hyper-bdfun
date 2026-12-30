package com.aritxonly.teakui.modal

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.TeakSheet
import com.aritxonly.teakui.ThemeMode
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 带自定义高度和内容槽的标题弹层。 */
@Composable
fun TeakOverlaySheet(visible: Boolean, title: String, onDismiss: () -> Unit,
    modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (LocalTeakThemeMode.current in setOf(ThemeMode.Color, ThemeMode.Origin)) {
        TeakSheet(visible, title, onDismiss) { Box(modifier) { content() } }
    } else {
        OverlayBottomSheet(show = visible, modifier = modifier, title = title,
            backgroundColor = MiuixTheme.colorScheme.background, insideMargin = DpSize(0.dp, 0.dp),
            onDismissRequest = onDismiss) { content() }
    }
}
