package com.aritxonly.bdfun.ui

import android.content.ClipData
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.VideoAiContextBundle
import com.aritxonly.bdfun.core.domain.formatAiTimestampMs
import com.aritxonly.bdfun.core.domain.formatAiTimestampSec
import com.aritxonly.bdfun.core.model.video.VideoAiSummary
import com.aritxonly.bdfun.core.model.video.VideoAiSummaryPart
import com.aritxonly.bdfun.core.model.video.VideoAiSummarySection
import com.aritxonly.bdfun.design.HyperActionSheet
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.LucideIcons
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class VideoAiExportToggleState(
    val includeComments: Boolean = true,
    val includeCurrentProgress: Boolean = true,
    val includeDanmakuPeaks: Boolean = false,
    val includeScreenshot: Boolean = false,
)

data class VideoAiSignalStats(
    val subtitleCount: Int = 0,
    val subtitleLanguage: String = "",
    val chapterCount: Int = 0,
    val topCommentCount: Int = 0,
    val danmakuCount: Int = 0,
    val positionMs: Long = 0L,
)

data class VideoAiSummarySheetState(
    val aiSummaryLoading: Boolean = false,
    val aiSummary: VideoAiSummary? = null,
    val contextLoading: Boolean = false,
    val signals: VideoAiSignalStats = VideoAiSignalStats(),
    val toggles: VideoAiExportToggleState = VideoAiExportToggleState(),
    val bundle: VideoAiContextBundle? = null,
    val sharing: Boolean = false,
)

class VideoAiSummarySheetActions(
    val onSeekTo: (Long) -> Unit,
    val onUpdateToggles: (VideoAiExportToggleState) -> Unit,
    val onCopyPlainText: (VideoAiContextBundle) -> Boolean,
    val onShareMarkdown: (VideoAiContextBundle, Boolean) -> Unit,
    val onBuildDragClipData: (VideoAiContextBundle) -> ClipData?,
)

@Composable
fun VideoAiSummarySheet(
    visible: Boolean,
    state: VideoAiSummarySheetState,
    actions: VideoAiSummarySheetActions,
    onDismiss: () -> Unit,
    maxBodyHeight: Dp? = null,
) {
    HyperActionSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "AI 总结",
        maxBodyHeight = maxBodyHeight,
    ) {
        AiOfficialSummarySection(state.aiSummaryLoading, state.aiSummary, actions.onSeekTo)
        Spacer(Modifier.height(16.dp))
        AiContextPackagerSection(state, actions)
    }
}

@Composable
private fun AiOfficialSummarySection(
    loading: Boolean,
    summary: VideoAiSummary?,
    onSeekTo: (Long) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Text("B 站官方 AI 总结", color = colors.onBackgroundVariant, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    val cardShape = HyperCornerShape(16.dp)
    if (loading) {
        Box(
            modifier = Modifier.fillMaxWidth().clip(cardShape).background(colors.surfaceContainerHigh)
                .padding(vertical = 22.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            TeakLoadingIndicator(label = "正在加载官方总结…")
        }
        return
    }
    if (summary?.available == true) {
        AiOfficialSummaryCard(summary, onSeekTo)
    } else {
        Box(
            modifier = Modifier.fillMaxWidth().clip(cardShape).background(colors.surfaceContainerHigh)
                .padding(horizontal = 14.dp, vertical = 13.dp),
        ) {
            Text(
                text = "当前视频暂无官方 AI 总结，可打包字幕与视频上下文发送给超级小爱或其他 AI",
                color = colors.onBackgroundVariant, fontSize = 13.sp, lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun AiOfficialSummaryCard(summary: VideoAiSummary, onSeekTo: (Long) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().clip(HyperCornerShape(16.dp))
            .background(colors.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (summary.summary.isNotBlank()) {
            Text(summary.summary.trim(), color = colors.onSurface, fontSize = 13.5.sp, lineHeight = 20.sp)
        }
        summary.sections.forEach { section -> AiSummarySectionItem(section, onSeekTo) }
    }
}

@Composable
private fun AiSummarySectionItem(section: VideoAiSummarySection, onSeekTo: (Long) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AiTimestampPill(section.timestampSec, onSeekTo)
            Spacer(Modifier.width(8.dp))
            Text(
                text = section.title, color = colors.onSurface,
                fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp,
            )
        }
        section.parts.forEach { part -> AiSummaryPartRow(part, onSeekTo) }
    }
}

@Composable
private fun AiSummaryPartRow(part: VideoAiSummaryPart, onSeekTo: (Long) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.Top) {
        AiTimestampPill(part.timestampSec, onSeekTo, subtle = true)
        Spacer(Modifier.width(8.dp))
        Text(
            text = part.content, color = colors.onBackgroundVariant,
            fontSize = 12.5.sp, lineHeight = 18.5.sp, modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AiTimestampPill(timestampSec: Long, onSeekTo: (Long) -> Unit, subtle: Boolean = false) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    val bg = if (subtle) colors.primary.copy(alpha = 0.09f) else colors.primary.copy(alpha = 0.14f)
    Box(
        modifier = Modifier.clip(Capsule()).background(bg)
            .clickable(interactionSource = null, indication = null) {
                tapFeedback()
                onSeekTo(timestampSec.coerceAtLeast(0L) * 1_000L)
            }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "[${formatAiTimestampSec(timestampSec)}]",
            color = colors.primary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}

@Composable
private fun AiContextPackagerSection(
    state: VideoAiSummarySheetState,
    actions: VideoAiSummarySheetActions,
) {
    val colors = MiuixTheme.colorScheme
    Text(
        text = "打包上下文给超级小爱 / 外部 AI",
        color = colors.onBackgroundVariant, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(8.dp))
    Column(
        modifier = Modifier.fillMaxWidth().clip(HyperCornerShape(16.dp))
            .background(colors.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AiSignalSummaryLine(state.signals, state.contextLoading, state.bundle)
        AiTogglePillGroup(state.toggles, actions.onUpdateToggles)
        AiExportActionRow(state, actions)
        AiDragExportPill(state.bundle, actions.onBuildDragClipData)
    }
}

@Composable
private fun AiSignalSummaryLine(
    signals: VideoAiSignalStats,
    loading: Boolean,
    bundle: VideoAiContextBundle?,
) {
    val colors = MiuixTheme.colorScheme
    val subtitleText = when {
        signals.subtitleCount > 0 -> {
            val lang = signals.subtitleLanguage.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
            "字幕 ${signals.subtitleCount} 条$lang"
        }
        loading -> "字幕读取中…"
        else -> "字幕 0 条"
    }
    val summaryLine = listOf(
        subtitleText, "章节 ${signals.chapterCount}", "热评 ${signals.topCommentCount}",
        "弹幕 ${signals.danmakuCount}", "进度 ${formatAiTimestampMs(signals.positionMs)}",
    ).joinToString(" · ")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(summaryLine, color = colors.onBackgroundVariant, fontSize = 12.sp, lineHeight = 17.sp)
        if (bundle?.truncated == true) {
            Text(
                text = "剪贴板已按口令长度智能截取，分享或拖入 .md 可附带全量字幕",
                color = colors.onBackgroundVariant.copy(alpha = 0.78f), fontSize = 11.sp, lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun AiTogglePillGroup(
    toggles: VideoAiExportToggleState,
    onUpdate: (VideoAiExportToggleState) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AiTogglePill("热评勘误", toggles.includeComments) {
            onUpdate(toggles.copy(includeComments = !toggles.includeComments))
        }
        AiTogglePill("当前进度", toggles.includeCurrentProgress) {
            onUpdate(toggles.copy(includeCurrentProgress = !toggles.includeCurrentProgress))
        }
        AiTogglePill("高能弹幕点", toggles.includeDanmakuPeaks) {
            onUpdate(toggles.copy(includeDanmakuPeaks = !toggles.includeDanmakuPeaks))
        }
        AiTogglePill("附带画面截图", toggles.includeScreenshot) {
            onUpdate(toggles.copy(includeScreenshot = !toggles.includeScreenshot))
        }
    }
}

@Composable
private fun AiTogglePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    val shape = Capsule()
    val bg = if (selected) colors.primary.copy(alpha = 0.15f) else colors.onBackground.copy(alpha = 0.05f)
    val stroke = if (selected) colors.primary.copy(alpha = 0.44f) else colors.onBackground.copy(alpha = 0.12f)
    Box(
        modifier = Modifier.height(30.dp).clip(shape).background(bg).border(0.8.dp, stroke, shape)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label, color = if (selected) colors.primary else colors.onBackgroundVariant,
            fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
        )
    }
}

@Composable
private fun AiExportActionRow(state: VideoAiSummarySheetState, actions: VideoAiSummarySheetActions) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    val bundle = state.bundle
    var copiedNonce by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copiedNonce) {
        if (copiedNonce > 0) {
            copied = true
            delay(1_800L)
            copied = false
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier.weight(1f).height(40.dp).clip(Capsule())
                .background(if (bundle != null) colors.primary else colors.primary.copy(alpha = 0.4f))
                .clickable(interactionSource = null, indication = null, enabled = bundle != null) {
                    val target = bundle ?: return@clickable
                    tapFeedback()
                    if (actions.onCopyPlainText(target)) copiedNonce++
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (copied) "已复制" else "复制给 AI",
                color = colors.onPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        }
        val shareEnabled = bundle != null && !state.sharing
        Box(
            modifier = Modifier.weight(1f).height(40.dp).clip(Capsule())
                .background(colors.onBackground.copy(alpha = 0.08f))
                .border(0.8.dp, colors.onBackground.copy(alpha = 0.14f), Capsule())
                .clickable(interactionSource = null, indication = null, enabled = shareEnabled) {
                    val target = bundle ?: return@clickable
                    tapFeedback()
                    actions.onShareMarkdown(target, state.toggles.includeScreenshot)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "分享 .md", color = if (shareEnabled) colors.onSurface else colors.onBackgroundVariant,
                fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            )
        }
    }
}

@Composable
private fun AiDragExportPill(
    bundle: VideoAiContextBundle?,
    onBuildDragClipData: (VideoAiContextBundle) -> ClipData?,
) {
    val colors = MiuixTheme.colorScheme
    val shape = Capsule()
    Row(
        modifier = Modifier.fillMaxWidth().height(38.dp).clip(shape)
            .background(colors.primary.copy(alpha = 0.09f))
            .border(0.8.dp, colors.primary.copy(alpha = 0.28f), shape)
            .then(
                if (bundle != null) {
                    Modifier.dragAndDropSource(transferData = {
                        onBuildDragClipData(bundle)?.let { clipData ->
                            DragAndDropTransferData(
                                clipData = clipData,
                                flags = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
                            )
                        }
                    })
                } else Modifier,
            )
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(LucideIcons.Send, tint = colors.primary, size = 14.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            text = "长按拖入小窗 AI / 笔记", color = colors.primary, fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
