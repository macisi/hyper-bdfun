package com.aritxonly.teakui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 页内文本操作，Hyper 保留原始按钮默认值和可选的透明主色样式。 */
@Composable
fun TeakTextAction(text: String, onClick: () -> Unit, accent: Boolean = false, compact: Boolean = false) {
    if (accent && compact) {
        TextButton(
            text = text,
            onClick = onClick,
            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.primary),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        )
    } else if (accent) {
        TextButton(
            text = text,
            onClick = onClick,
            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.primary),
        )
    } else {
        TextButton(text = text, onClick = onClick)
    }
}
