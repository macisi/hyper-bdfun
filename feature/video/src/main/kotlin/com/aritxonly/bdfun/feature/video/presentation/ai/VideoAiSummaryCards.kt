package com.aritxonly.bdfun.ui

import android.content.ClipData
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.VideoAiContextBundle
import com.aritxonly.bdfun.core.domain.formatAiTimestampMs
import com.aritxonly.bdfun.core.domain.formatAiTimestampSec
import com.aritxonly.bdfun.core.model.video.VideoAiSummary
import com.aritxonly.bdfun.core.model.video.VideoAiSummaryPart
import com.aritxonly.bdfun.core.model.video.VideoAiSummarySection
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Send
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun aiSummaryCardColors(): CardColors =
    CardDefaults.defaultColors(color = hyperSheetCardColor())

@Composable
internal fun Modifier.aiSummaryCardBorder(): Modifier {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    if (!isDark) return this
    return this.border(0.6.dp, Color.White.copy(alpha = 0.07f), HyperCornerShape(CardDefaults.CornerRadius))
}

internal fun formatOfficialAiSummaryText(summary: VideoAiSummary): String = buildString {
    if (summary.summary.isNotBlank()) appendLine(summary.summary.trim())
    summary.sections.forEach { section ->
        appendLine()
        appendLine("[${formatAiTimestampSec(section.timestampSec)}] ${section.title}")
        section.parts.forEach { part ->
            appendLine("  [${formatAiTimestampSec(part.timestampSec)}] ${part.content}")
        }
    }
}.trim()

@Composable
internal fun AiOfficialSummarySection(
    loading: Boolean,
    error: String?,
    summary: VideoAiSummary?,
    onSeekTo: (Long) -> Unit,
    onRetry: () -> Unit,
    onCopySummary: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SmallTitle(
            text = "B 站官方 AI 总结",
            insideMargin = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        )
        if (!loading && error == null && summary?.available == true) {
            AiCopyOfficialButton(summary, onCopySummary)
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth().aiSummaryCardBorder(),
        colors = aiSummaryCardColors(),
    ) {
        when {
            loading -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { TeakLoadingIndicator(label = "正在加载官方总结…") }
            error != null -> BasicComponent(
                title = "官方总结加载失败",
                summary = error.ifBlank { "请检查网络后重试" },
                endActions = { AiRetryButton(onRetry) },
            )
            summary?.available == true -> AiOfficialSummaryCardContent(summary, onSeekTo)
            else -> BasicComponent(
                title = "当前视频暂无官方 AI 总结",
                summary = "可在下方打包字幕与上下文发送给外部 AI",
            )
        }
    }
}

@Composable
private fun AiCopyOfficialButton(summary: VideoAiSummary, onCopySummary: (String) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    var copiedNonce by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copiedNonce) {
        if (copiedNonce > 0) {
            copied = true
            delay(1_600L)
            copied = false
        }
    }
    Row(
        modifier = Modifier
            .heightIn(min = 30.dp)
            .clip(CircleShape)
            .background(colors.primary.copy(alpha = 0.12f))
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
            ) {
                tapFeedback()
                onCopySummary(formatOfficialAiSummaryText(summary))
                copiedNonce++
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppGlyph(if (copied) MiuixIcons.Symbol.Ok else MiuixIcons.Symbol.Copy, tint = colors.primary, size = 14.dp)
        Text(
            text = if (copied) "已复制" else "复制总结",
            color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}

@Composable
private fun AiRetryButton(onRetry: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    Row(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(CircleShape)
            .background(colors.primary.copy(alpha = 0.14f))
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
            ) {
                tapFeedback()
                onRetry()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppGlyph(MiuixIcons.Symbol.Refresh, tint = colors.primary, size = 14.dp)
        Text("重试", color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun AiOfficialSummaryCardContent(summary: VideoAiSummary, onSeekTo: (Long) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (summary.summary.isNotBlank()) {
            Text(summary.summary.trim(), color = colors.onSurface, fontSize = 14.sp, lineHeight = 21.sp)
        }
        summary.sections.forEach { section -> AiSummarySectionItem(section, onSeekTo) }
    }
}

@Composable
private fun AiSummarySectionItem(section: VideoAiSummarySection, onSeekTo: (Long) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AiTimestampButton(section.timestampSec, onSeekTo)
            Spacer(Modifier.width(8.dp))
            Text(
                text = section.title, color = colors.onSurface,
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp,
            )
        }
        section.parts.forEach { part -> AiSummaryPartRow(part, onSeekTo) }
    }
}

@Composable
private fun AiSummaryPartRow(part: VideoAiSummaryPart, onSeekTo: (Long) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.Top) {
        AiTimestampButton(part.timestampSec, onSeekTo, subtle = true)
        Spacer(Modifier.width(8.dp))
        Text(
            text = part.content,
            color = colors.onSurface.copy(alpha = 0.86f),
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f).padding(top = 4.dp),
        )
    }
}

@Composable
private fun AiTimestampButton(timestampSec: Long, onSeekTo: (Long) -> Unit, subtle: Boolean = false) {
    val colors = MiuixTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val tapFeedback = rememberTeakTapFeedback()
    val alpha = when {
        isDark && subtle -> 0.14f
        isDark -> 0.20f
        subtle -> 0.09f
        else -> 0.14f
    }
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 54.dp, minHeight = 28.dp)
            .clip(HyperCornerShape(8.dp))
            .background(colors.primary.copy(alpha = alpha))
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
            ) {
                tapFeedback()
                onSeekTo(timestampSec.coerceAtLeast(0L) * 1_000L)
            }
            .padding(horizontal = 7.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "[${formatAiTimestampSec(timestampSec)}]",
            color = colors.primary,
            style = TextStyle(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
internal fun AiContextSummaryRow(
    signals: VideoAiSignalStats,
    loading: Boolean,
    estimatedCharCount: Int,
    bundle: VideoAiContextBundle?,
    previewText: String,
) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    var expanded by remember { mutableStateOf(false) }
    val items = buildList {
        when {
            signals.subtitleCount > 0 -> {
                val lang = signals.subtitleLanguage.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                add("字幕 ${signals.subtitleCount}$lang")
            }
            loading -> add("字幕读取中…")
        }
        if (signals.chapterCount > 0) add("章节 ${signals.chapterCount}")
        if (signals.topCommentCount > 0) add("热评 ${signals.topCommentCount}")
        if (signals.danmakuCount > 0) add("弹幕 ${signals.danmakuCount}")
        if (estimatedCharCount > 0) add(formatEstimatedChars(estimatedCharCount))
    }
    val summary = buildString {
        append(if (items.isNotEmpty()) items.joinToString(" · ") else "正在收集视频上下文…")
        if (bundle?.truncated == true) append("\n剪贴板已按长度截取，分享 .md 可附带全量字幕")
    }
    val hasPreview = previewText.isNotBlank()
    BasicComponent(
        title = "上下文内容",
        summary = summary,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        onClick = if (hasPreview) ({ tapFeedback(); expanded = !expanded }) else null,
        endActions = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = formatAiTimestampMs(signals.positionMs),
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
                if (hasPreview) {
                    AppGlyph(
                        MiuixIcons.Symbol.ChevronForward,
                        tint = colors.onBackgroundVariant, size = 16.dp,
                        modifier = Modifier.graphicsLayer { rotationZ = if (expanded) -90f else 90f },
                        contentDescription = if (expanded) "收起预览" else "展开预览",
                    )
                }
            }
        },
        bottomAction = if (hasPreview && expanded) ({
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                cornerRadius = 12.dp,
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                colors = CardDefaults.defaultColors(color = colors.onBackground.copy(alpha = 0.05f)),
            ) {
                Text(
                    text = previewText,
                    color = colors.onBackgroundVariant, fontSize = 12.sp, lineHeight = 17.sp,
                    maxLines = 14, overflow = TextOverflow.Ellipsis,
                )
            }
        }) else null,
    )
}

private fun formatEstimatedChars(count: Int): String =
    if (count >= 1000) "约 ${"%.1f".format(count / 1000f)}k 字" else "$count 字"

@Composable
internal fun AiDragExportRow(
    bundle: VideoAiContextBundle?,
    onBuildDragClipData: (VideoAiContextBundle) -> ClipData?,
    onDragTapHint: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    val dragMod = if (bundle != null) {
        Modifier.dragAndDropSource(transferData = {
            onBuildDragClipData(bundle)?.let { clipData ->
                DragAndDropTransferData(
                    clipData = clipData,
                    flags = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
                )
            }
        })
    } else Modifier
    BasicComponent(
        modifier = dragMod,
        title = "拖入小窗 AI / 笔记",
        summary = "长按此行拖动到分屏或小窗",
        enabled = bundle != null,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        startAction = {
            AppGlyph(
                MiuixIcons.Symbol.Send,
                tint = if (bundle != null) colors.primary else colors.onBackgroundVariant,
                size = 18.dp,
            )
        },
        onClick = { tapFeedback(); onDragTapHint() },
    )
}
