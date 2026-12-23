package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.clipRevealHeight
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.aritxonly.bdfun.design.revealBlur
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.aritxonly.teakui.chrome.TeakMotion
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ExpandableCommentText(
    content: EmoteTextContent,
    style: EmoteTextStyle,
    onMentionClick: (Long) -> Unit,
    onSeek: ((Int) -> Unit)?,
) {
    var expanded by remember(content.text) { mutableStateOf(false) }
    var foldedLayout by remember(content.text) { mutableStateOf<TextLayoutResult?>(null) }
    val expandable = foldedLayout != null
    var collapsedHeight by remember(content.text) { mutableIntStateOf(0) }
    val phase = if (expandable) {
        animateFloatAsState(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = tween(if (TeakMotion.enabled) 420 else 0, easing = LinearEasing),
            label = "comment_expand",
        ).value
    } else 0f
    val progress = FastOutSlowInEasing.transform(phase)
    // 静止时只排版一份正文。展开期间按全文高度插值，箭头跟随容器底边。
    val folded = !expanded && progress == 0f
    val moving = !folded && (!expanded || progress < 1f)
    TrackCommentExpansion(moving, expanded, phase)
    val gap = with(LocalDensity.current) { 24.dp.toSp() }
    Box(Modifier.fillMaxWidth().clipRevealHeight(progress)) {
        EmoteText(
            content = content,
            style = if (folded) style.copy(maxLines = 6) else style,
            decorations = if (folded) EmoteTextDecorations(overflow = androidx.compose.ui.text.style.TextOverflow.Clip)
                else EmoteTextDecorations(endGap = gap),
            modifier = Modifier.fillMaxWidth()
                .layout { measurable, constraints ->
                    val child = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
                    val height = if (folded || collapsedHeight == 0) child.height
                        else collapsedHeight + ((child.height - collapsedHeight) * progress).roundToInt()
                    layout(child.width, constraints.constrainHeight(height)) { child.placeRelative(0, 0) }
                }
                .revealBlur(collapsedHeight.toFloat(), progress)
                .commentArrowSpace(foldedLayout, collapsedHeight, progress, style),
            onMentionClick = onMentionClick,
            onSeek = onSeek,
            onTextLayout = { result ->
                if (folded) {
                    foldedLayout = result.takeIf { it.lineCount == 6 && it.didOverflowHeight }
                    collapsedHeight = result.size.height
                } else if (result.lineCount > 6) {
                    collapsedHeight = result.getLineBottom(5).roundToInt()
                } else {
                    expanded = false
                    foldedLayout = null
                }
            },
        )
        if (expandable) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(22.dp)
                    .clickable(interactionSource = null, indication = null,
                        onClickLabel = if (expanded) "收起评论" else "展开评论") { expanded = !expanded },
                contentAlignment = Alignment.Center,
            ) {
                AppGlyph(teakIcons.drawables.ChevronDown, tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    size = 14.dp, modifier = Modifier.graphicsLayer { rotationZ = 180f * progress })
            }
        }
    }
}

/** 第六行保留完整字形，省略号与隐藏的行尾交叉淡化。遮罩先于模糊绘制。 */
@Composable
private fun Modifier.commentArrowSpace(
    folded: TextLayoutResult?, collapsedHeight: Int, progress: Float, style: EmoteTextStyle,
): Modifier {
    if (folded == null || progress >= 1f) return this
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val dots = remember(measurer, style) {
        measurer.measure("…", TextStyle(fontSize = style.fontSize, fontWeight = style.fontWeight))
    }
    val limit = folded.size.width - with(density) { 24.dp.toPx() }
    val x = remember(folded, limit, dots) {
        val right = (limit - dots.size.width).coerceAtLeast(0f)
        val y = (folded.getLineTop(5) + folded.getLineBottom(5)) / 2f
        val start = folded.getLineStart(5)
        val end = folded.getLineEnd(5, visibleEnd = true).coerceAtLeast(start)
        val index = folded.getOffsetForPosition(Offset(right, y)).coerceIn(start, end)
        val edge = folded.getHorizontalPosition(index, usePrimaryDirection = true)
        when {
            folded.getLineRight(5) <= right -> folded.getLineRight(5)
            index == start -> 0f
            edge <= right -> edge
            else -> folded.getBoundingBox(index - 1).left
        }.coerceIn(0f, right)
    }
    val paint = remember { Paint() }
    return drawWithContent {
        val travel = (size.height - collapsedHeight).coerceAtLeast(0f) * progress
        val line = (folded.getLineBottom(5) - folded.getLineTop(5)).coerceAtLeast(1f)
        val fade = (travel / line).coerceIn(0f, 1f)
        val tail = Rect(x, folded.getLineTop(5), size.width, collapsedHeight.toFloat())
        // 箭头离开第六行时逐渐显出原文。只在行尾的小矩形内做透明度合成。
        fun drawBody() {
            if (travel > 0f) {
                // 仅在模糊前给移动中的箭头让位，外层保留完整扩散边缘。
                val top = maxOf(collapsedHeight.toFloat(), collapsedHeight + travel - 22.dp.toPx())
                clipRect(left = size.width - 24.dp.toPx(), top = top, clipOp = ClipOp.Difference) {
                    this@drawWithContent.drawContent()
                }
            } else drawContent()
        }
        if (fade < 1f) {
            clipRect(tail.left, tail.top, tail.right, tail.bottom, ClipOp.Difference) {
                drawBody()
            }
            if (fade > 0f) {
                paint.alpha = fade
                clipRect(tail.left, tail.top, tail.right, tail.bottom) {
                    drawContext.canvas.withSaveLayer(tail, paint) { this@drawWithContent.drawContent() }
                }
            }
            drawText(dots, color = style.color, alpha = 1f - fade,
                topLeft = Offset(x, folded.lastBaseline - dots.firstBaseline))
        } else {
            drawBody()
        }
    }
}
