package com.aritxonly.bdfun.ui

import android.content.ClipData
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.VideoAiContextBundle
import com.aritxonly.bdfun.core.model.video.VideoAiSummary
import com.aritxonly.bdfun.design.HyperActionSheet
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles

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
    val aiSummaryError: String? = null,
    val contextLoading: Boolean = false,
    val signals: VideoAiSignalStats = VideoAiSignalStats(),
    val toggles: VideoAiExportToggleState = VideoAiExportToggleState(),
    val bundle: VideoAiContextBundle? = null,
    val sharing: Boolean = false,
    val estimatedCharCount: Int = 0,
    val previewText: String = "",
)

class VideoAiSummarySheetActions(
    val onSeekTo: (Long) -> Unit,
    val onUpdateToggles: (VideoAiExportToggleState) -> Unit,
    val onCopyPlainText: (VideoAiContextBundle) -> Boolean,
    val onShareMarkdown: (VideoAiContextBundle, Boolean) -> Unit,
    val onBuildDragClipData: (VideoAiContextBundle) -> ClipData?,
    val onRetryOfficialSummary: () -> Unit = {},
    val onCopyOfficialSummary: (String) -> Unit = {},
    val onDragTapHint: () -> Unit = {},
)

internal fun aiSummarySheetTextStyles(base: TextStyles): TextStyles = base.copy(
    headline1 = base.headline1.copy(fontSize = 15.sp),
    body2 = base.body2.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
    subtitle = base.subtitle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    button = base.button.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun VideoAiSummarySheet(
    visible: Boolean,
    state: VideoAiSummarySheetState,
    actions: VideoAiSummarySheetActions,
    onDismiss: () -> Unit,
    maxBodyHeight: Dp? = null,
) {
    MiuixTheme(
        colors = MiuixTheme.colorScheme,
        textStyles = aiSummarySheetTextStyles(MiuixTheme.textStyles),
    ) {
        HyperActionSheet(
            visible = visible,
            onDismiss = onDismiss,
            title = "AI 总结",
            maxBodyHeight = maxBodyHeight,
            enableWindowBlur = (maxBodyHeight == null),
            wrapContent = true,
            contentFadeHeight = 12.dp,
            bottomBar = { AiSheetBottomActions(state, actions) },
        ) {
            AiOfficialSummarySection(
                loading = state.aiSummaryLoading,
                error = state.aiSummaryError,
                summary = state.aiSummary,
                onSeekTo = actions.onSeekTo,
                onRetry = actions.onRetryOfficialSummary,
                onCopySummary = actions.onCopyOfficialSummary,
            )
            Spacer(Modifier.height(12.dp))
            AiContextPackagerSection(state, actions)
        }
    }
}

@Composable
private fun AiSheetBottomActions(
    state: VideoAiSummarySheetState,
    actions: VideoAiSummarySheetActions,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 0.5.dp, color = MiuixTheme.colorScheme.dividerLine)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 14.dp),
        ) {
            AiExportActionRow(state, actions)
        }
    }
}

@Composable
private fun AiContextPackagerSection(
    state: VideoAiSummarySheetState,
    actions: VideoAiSummarySheetActions,
) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    val hasOfficial = state.aiSummary?.available == true
    var optionsExpanded by remember(hasOfficial) { mutableStateOf(!hasOfficial) }
    val selectedSummary = buildSelectedToggleSummary(state.toggles, state.signals, state.contextLoading)
    SmallTitle(
        text = "打包上下文给超级小爱 / 外部 AI",
        insideMargin = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
    )
    Card(
        modifier = Modifier.fillMaxWidth().aiSummaryCardBorder(),
        colors = aiSummaryCardColors(),
    ) {
        AiContextSummaryRow(
            signals = state.signals,
            loading = state.contextLoading,
            estimatedCharCount = state.estimatedCharCount,
            bundle = state.bundle,
            previewText = state.previewText,
        )
        BasicComponent(
            title = "打包选项",
            summary = selectedSummary,
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            onClick = { tapFeedback(); optionsExpanded = !optionsExpanded },
            endActions = {
                AppGlyph(
                    MiuixIcons.Symbol.ChevronForward,
                    tint = colors.onBackgroundVariant,
                    size = 16.dp,
                    modifier = Modifier.graphicsLayer { rotationZ = if (optionsExpanded) -90f else 90f },
                    contentDescription = if (optionsExpanded) "收起打包选项" else "展开打包选项",
                )
            },
        )
        if (optionsExpanded) {
            AiPackagerToggleRows(state, actions)
        }
        AiDragExportRow(state.bundle, actions.onBuildDragClipData, actions.onDragTapHint)
    }
}

@Composable
private fun AiPackagerToggleRows(
    state: VideoAiSummarySheetState,
    actions: VideoAiSummarySheetActions,
) {
    val colors = MiuixTheme.colorScheme
    val rowMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    val switchColors = SwitchDefaults.switchColors(
        uncheckedTrackColor = colors.onSurface.copy(alpha = 0.16f),
        disabledUncheckedTrackColor = colors.onSurface.copy(alpha = 0.09f),
    )
    val commentsEnabled = state.contextLoading || state.signals.topCommentCount > 0
    val danmakuEnabled = state.contextLoading || state.signals.danmakuCount > 0
    SwitchPreference(
        checked = state.toggles.includeComments && commentsEnabled,
        onCheckedChange = { actions.onUpdateToggles(state.toggles.copy(includeComments = it)) },
        title = "热评勘误",
        summary = if (!state.contextLoading && state.signals.topCommentCount == 0) "当前视频暂无热评" else null,
        enabled = commentsEnabled,
        switchColors = switchColors,
        insideMargin = rowMargin,
    )
    SwitchPreference(
        checked = state.toggles.includeCurrentProgress,
        onCheckedChange = { actions.onUpdateToggles(state.toggles.copy(includeCurrentProgress = it)) },
        title = "当前进度",
        switchColors = switchColors,
        insideMargin = rowMargin,
    )
    SwitchPreference(
        checked = state.toggles.includeDanmakuPeaks && danmakuEnabled,
        onCheckedChange = { actions.onUpdateToggles(state.toggles.copy(includeDanmakuPeaks = it)) },
        title = "高能弹幕点",
        summary = if (!state.contextLoading && state.signals.danmakuCount == 0) "当前视频暂无弹幕" else null,
        enabled = danmakuEnabled,
        switchColors = switchColors,
        insideMargin = rowMargin,
    )
    SwitchPreference(
        checked = state.toggles.includeScreenshot,
        onCheckedChange = { actions.onUpdateToggles(state.toggles.copy(includeScreenshot = it)) },
        title = "分享附带截图",
        summary = "分享 .md 时截取当前纯净画面",
        switchColors = switchColors,
        insideMargin = rowMargin,
    )
}

private fun buildSelectedToggleSummary(
    toggles: VideoAiExportToggleState,
    signals: VideoAiSignalStats,
    loading: Boolean,
): String = buildList {
    if (toggles.includeComments && (loading || signals.topCommentCount > 0)) add("热评勘误")
    if (toggles.includeCurrentProgress) add("当前进度")
    if (toggles.includeDanmakuPeaks && (loading || signals.danmakuCount > 0)) add("高能弹幕点")
    if (toggles.includeScreenshot) add("分享附带截图")
}.ifEmpty { listOf("仅基础信息与字幕") }.joinToString(" · ")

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
    val shareEnabled = bundle != null && !state.sharing
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = {
                val target = bundle ?: return@Button
                tapFeedback()
                if (actions.onCopyPlainText(target)) copiedNonce++
            },
            enabled = bundle != null,
            modifier = Modifier.weight(1f),
            cornerRadius = 16.dp,
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            AppGlyph(if (copied) MiuixIcons.Symbol.Ok else MiuixIcons.Symbol.Copy, tint = colors.onPrimary, size = 16.dp)
            Spacer(Modifier.width(6.dp))
            Text(if (copied) "已复制" else "复制给 AI", color = colors.onPrimary, style = MiuixTheme.textStyles.button, maxLines = 1)
        }
        Button(
            onClick = {
                val target = bundle ?: return@Button
                tapFeedback()
                actions.onShareMarkdown(target, state.toggles.includeScreenshot)
            },
            enabled = shareEnabled,
            modifier = Modifier.weight(1f),
            cornerRadius = 16.dp,
            colors = ButtonDefaults.buttonColors(),
        ) {
            val contentTint = if (shareEnabled) colors.onSecondaryVariant else colors.disabledOnSecondaryVariant
            AppGlyph(MiuixIcons.Symbol.Share, tint = contentTint, size = 16.dp)
            Spacer(Modifier.width(6.dp))
            Text(if (state.sharing) "准备中…" else "分享 .md", color = contentTint, style = MiuixTheme.textStyles.button, maxLines = 1)
        }
    }
}
