package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import java.text.BreakIterator

@Composable
internal fun ReplyPreviewText(
    text: AnnotatedString,
    inline: Map<String, InlineTextContent>,
    style: EmoteTextStyle,
    modifier: Modifier = Modifier,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    val typography = LocalTextStyle.current.merge(TextStyle(
        fontSize = style.fontSize, lineHeight = style.lineHeight, fontWeight = style.fontWeight,
    ))
    val view = LocalViewConfiguration.current
    // 避免作者链接的最小触控区域扩展到正文或相邻回复。
    val precise = remember(view) { object : ViewConfiguration by view {
        override val minimumTouchTargetSize = DpSize.Zero
    } }
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val shown = remember(text, inline, typography, width, measurer) {
            val placeholders = text.getStringAnnotations(0, text.length).mapNotNull { range ->
                inline[range.item]?.let { AnnotatedString.Range(it.placeholder, range.start, range.end) }
            }.sortedBy { it.start }
            fitReplyPreview(text, placeholders) { candidate, slots ->
                val layout = measurer.measure(candidate, typography, placeholders = slots,
                    maxLines = 2, constraints = Constraints(maxWidth = width))
                !layout.hasVisualOverflow && layout.placeholderRects.lastOrNull() != null
            }
        }
        CompositionLocalProvider(LocalViewConfiguration provides precise) {
            AnnotatedEmoteText(shown, inline, style, Modifier.fillMaxWidth(), TextOverflow.Clip, onTextLayout)
        }
    }
}

internal fun fitReplyPreview(
    text: AnnotatedString, slots: List<AnnotatedString.Range<Placeholder>>,
    fits: (AnnotatedString, List<AnnotatedString.Range<Placeholder>>) -> Boolean,
): AnnotatedString {
    val like = slots.lastOrNull() ?: return text
    if (fits(text, slots)) return text
    val suffix = text.subSequence(like.start, like.end)
    val breaks = BreakIterator.getCharacterInstance().apply { setText(text.text) }
    // 不切断组合字符、表情或徽标。续接原来的点赞注解，保留可点击的行内组件。
    fun candidate(end: Int) = buildAnnotatedString {
        append(text.subSequence(0, end))
        append("…")
        append(suffix)
    }
    fun safeEnd(index: Int): Int {
        val boundary = if (breaks.isBoundary(index)) index else breaks.preceding(index)
        return slots.firstOrNull { it.start < boundary && boundary < it.end }?.start ?: boundary
    }
    var low = 0
    var high = like.start
    while (low < high) {
        val mid = (low + high + 1) / 2
        val end = safeEnd(mid)
        val trial = candidate(end)
        val visible = slots.takeWhile { it.end <= end } +
            AnnotatedString.Range(like.item, end + 1, trial.length)
        if (fits(trial, visible)) low = mid else high = mid - 1
    }
    return candidate(safeEnd(low))
}
