package com.aritxonly.teakui.modal

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.window.WindowDialog as HyperDialog

/** 独立窗口弹层，适用于播放器全屏等需要保留原生窗口行为的页面。 */
@Composable
fun TeakWindowDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    insideMargin: DpSize? = null,
    content: @Composable () -> Unit,
) {
    if (LocalTeakThemeMode.current == ThemeMode.Origin) {
        MiuixDialog(show, onDismissRequest, title, summary, insideMargin = insideMargin, content = content)
    } else {
        HyperDialog(
            show = show,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            insideMargin = insideMargin ?: DialogDefaults.insideMargin,
            content = content,
        )
    }
}
