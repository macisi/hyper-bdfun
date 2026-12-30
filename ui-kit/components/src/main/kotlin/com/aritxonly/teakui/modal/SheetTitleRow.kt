package com.aritxonly.teakui.modal

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SheetTitleRow(
    title: String,
    startAction: (@Composable () -> Unit)?,
    endAction: (@Composable () -> Unit)?,
    modifier: Modifier,
    leadingTitle: Boolean = false,
) {
    Layout(modifier = modifier, content = {
        Box { startAction?.invoke() }
        Box { endAction?.invoke() }
        Text(title, style = MiuixTheme.textStyles.title4, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxWidth = width / 2)
        val start = children[0].measure(loose)
        val end = children[1].measure(loose)
        // 两侧都预留较宽控件的空间，让标题保持居中且省略在控件之外。
        val side = maxOf(start.width, end.width) + 12.dp.roundToPx()
        val gap = 12.dp.roundToPx()
        val titleWidth = if (leadingTitle) width - start.width - end.width - gap * 2 else width - 2 * side
        val text = children[2].measure(loose.copy(maxWidth = titleWidth.coerceAtLeast(0)))
        layout(width, height) {
            start.placeRelative(0, (height - start.height) / 2)
            end.placeRelative(width - end.width, (height - end.height) / 2)
            text.placeRelative(if (leadingTitle) start.width + gap else (width - text.width) / 2, (height - text.height) / 2)
        }
    }
}

@Composable
internal fun OriginSheetBack(onClick: () -> Unit) {
    com.aritxonly.teakui.chrome.TeakTopGlassButton(onClick, Modifier.semantics { contentDescription = "返回" }) {
        com.aritxonly.teakui.icons.AppGlyph(com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.current.Back,
            MiuixTheme.colorScheme.onBackground, size = 20.dp)
    }
}
