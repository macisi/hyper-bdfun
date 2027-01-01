package com.aritxonly.bdfun.feature.library.presentation

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.material.TeakSlotButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import com.aritxonly.teakui.settings.TeakCheckbox
import top.yukonga.miuix.kmp.basic.Icon
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.bdfun.core.domain.FavoriteFolderTitlePolicy
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Immutable
internal data class FavoriteFolderOption(
    val id: Long,
    val title: String,
    val count: Int,
    val selected: Boolean? = null,
)

@Immutable
internal data class FavoriteFolderSheetUiState(
    val title: String,
    val description: String,
    val folders: List<FavoriteFolderOption>,
    val loading: Boolean = false,
    val pendingFolderId: Long? = null,
    val saving: Boolean = false,
    val creatingFolder: Boolean = false,
    val createdFolderId: Long? = null,
    /** 单选用于「移动/复制到收藏夹」：点按行即执行；多选用于视频页勾选后再保存。 */
    val singleChoice: Boolean = false,
    val emptyMessage: String = "没有可用的收藏夹",
)

/** 上层结束批量选择时仍保留退场画面，避免标题、数量在关闭途中跳变。 */
@Stable
private class FavoriteSheetStateHolder(initial: FavoriteFolderSheetUiState) {
    var displayed by mutableStateOf(initial)
        private set
    fun update(show: Boolean, state: FavoriteFolderSheetUiState) { if (show) displayed = state }
}

@Composable
internal fun FavoriteFolderSheet(
    show: Boolean,
    state: FavoriteFolderSheetUiState,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
    /** 非 null 时「完成」只提交一次；视频页收藏用它做“选完再保存”。 */
    onConfirm: (() -> Unit)? = null,
    /** 非 null 时面板顶部出现「新建收藏夹」入口。 */
    onCreateFolder: ((title: String, isPublic: Boolean) -> Unit)? = null,
    maxBodyHeight: androidx.compose.ui.unit.Dp? = null,
) {
    val holder = remember { FavoriteSheetStateHolder(state) }
    SideEffect { holder.update(show, state) }
    val displayed = if (show) state else holder.displayed
    val busy = displayed.saving || displayed.pendingFolderId != null || displayed.creatingFolder
    val listState = rememberLazyListState()
    HyperWindowBottomSheet(
        show = show, title = displayed.title, onDismissRequest = onDismiss, allowDismiss = !busy,
        maxBodyHeight = maxBodyHeight,
        startAction = {
            TeakIconButton(onClick = onDismiss, enabled = !busy) { Icon(teakIcons.Close, "关闭") }
        },
        bottomBar = { FavoriteFolderBottomBar(displayed, busy, onDismiss, onConfirm) },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        val fadeBottom = listState.canScrollForward
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 4.dp)
                .folderListBottomFade(enabled = fadeBottom),
            contentPadding = PaddingValues(
                start = 20.dp + padding.calculateStartPadding(direction),
                end = 20.dp + padding.calculateEndPadding(direction),
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item("hint") {
                Text(displayed.description, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp))
            }
            if (onCreateFolder != null) {
                item("create") {
                    FavoriteFolderCreateSection(show, displayed, busy, onCreateFolder)
                }
            }
            if (displayed.loading && displayed.folders.isEmpty()) {
                item("loading") { FolderPlaceholder("正在读取收藏夹…") }
            } else if (displayed.folders.isEmpty()) {
                item("empty") { FolderPlaceholder(displayed.emptyMessage) }
            } else {
                items(displayed.folders, key = { it.id }) { folder ->
                    FolderRow(
                        folder = folder,
                        pending = displayed.pendingFolderId == folder.id,
                        enabled = show && !busy,
                        singleChoice = displayed.singleChoice,
                        onClick = { onSelect(folder.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteFolderBottomBar(
    displayed: FavoriteFolderSheetUiState,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (() -> Unit)?,
) {
    val secondary = displayed.singleChoice
    val label = when {
        displayed.saving -> "正在保存…"
        displayed.pendingFolderId != null -> "正在处理…"
        secondary -> "取消"
        else -> "完成"
    }
    val buttonColors = if (secondary) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColorsPrimary()
    TeakSlotButton(
        onClick = if (secondary) onDismiss else (onConfirm ?: onDismiss),
        enabled = !busy,
        colors = buttonColors,
        cornerRadius = 20.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
    ) {
        Text(
            label,
            color = if (secondary) buttonColors.contentColor else MiuixTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun FavoriteFolderCreateSection(
    show: Boolean,
    displayed: FavoriteFolderSheetUiState,
    busy: Boolean,
    onCreateFolder: (String, Boolean) -> Unit,
) {
    var expanded by remember(show) { mutableStateOf(false) }
    var title by remember(show) { mutableStateOf("") }
    var isPublic by remember(show) { mutableStateOf(false) }
    LaunchedEffect(displayed.createdFolderId) {
        if (displayed.createdFolderId != null) {
            expanded = false
            title = ""
            isPublic = false
        }
    }
    if (expanded) {
        FavoriteFolderCreateEditor(
            title = title,
            isPublic = isPublic,
            creating = displayed.creatingFolder,
            maxLength = FavoriteFolderTitlePolicy.MAX_LENGTH,
            onTitleChange = { title = it },
            onPublicChange = { isPublic = it },
            onCancel = {
                if (!displayed.creatingFolder) {
                    expanded = false
                    title = ""
                    isPublic = false
                }
            },
            onSubmit = {
                val name = title.trim()
                if (!displayed.creatingFolder && name.isNotEmpty()) onCreateFolder(name, isPublic)
            },
        )
    } else {
        FavoriteFolderCreateEntry(
            enabled = show && !busy && !displayed.loading,
            onClick = { expanded = true },
        )
    }
}

@Composable
private fun FolderRow(
    folder: FavoriteFolderOption, pending: Boolean, enabled: Boolean, singleChoice: Boolean, onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val selected = folder.selected == true
    val input = if (!singleChoice && folder.selected != null) Modifier.toggleable(
        value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() },
    ) else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    val sheetCard = hyperSheetCardColor()
    val background = if (selected && !singleChoice) colors.primary.copy(alpha = 0.12f)
    else sheetCard
    // 收藏夹行别做太高：上下各收窄，整张 sheet 能多放几项。
    Row(Modifier.fillMaxWidth().squircleSurface(background, 24.dp)
        .then(input).heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(teakIcons.Folder, null, Modifier.size(24.dp),
            tint = if (selected && !singleChoice) colors.primary else colors.onSurfaceVariantSummary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(folder.title, color = colors.onSurfaceContainer, fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    pending && singleChoice -> "正在处理…"
                    pending -> "正在保存…"
                    else -> "${folder.count} 个内容"
                },
                fontSize = 12.sp,
                color = if (pending) colors.primary else colors.onSurfaceVariantSummary,
            )
        }
        if (singleChoice) {
            Icon(
                teakIcons.ArrowRight, null, Modifier.size(18.dp),
                tint = colors.onSurfaceVariantSummary.copy(alpha = if (enabled) 0.72f else 0.3f),
            )
        } else if (folder.selected != null) {
            FolderSelectionCircle(selected = selected, enabled = enabled)
        }
    }
}

@Composable
private fun FolderSelectionCircle(selected: Boolean, enabled: Boolean) {
    val colors = MiuixTheme.colorScheme
    val ringAlpha by animateFloatAsState(
        targetValue = if (selected) 0f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "folder-ring-alpha",
    )
    val ringColor = colors.onSurfaceVariantSummary.copy(alpha = if (enabled) 0.48f else 0.24f)
    Box(
        modifier = Modifier
            .size(26.dp)
            .drawWithContent {
                drawContent()
                if (ringAlpha > 0f) {
                    val strokePx = 1.75.dp.toPx()
                    drawCircle(
                        color = ringColor,
                        radius = (size.minDimension - strokePx) / 2f,
                        style = Stroke(width = strokePx),
                        alpha = ringAlpha,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        TeakCheckbox(
            state = if (selected) ToggleableState.On else ToggleableState.Off,
            onClick = null,
            enabled = enabled,
            uncheckedBackground = Color.Transparent,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

private fun Modifier.folderListBottomFade(enabled: Boolean): Modifier {
    if (!enabled) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val fadePx = 20.dp.toPx().coerceAtMost(size.height)
            val mask = Brush.verticalGradient(
                colors = listOf(Color.White, Color.Transparent),
                startY = (size.height - fadePx).coerceAtLeast(0f),
                endY = size.height,
            )
            onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
}

@Composable
private fun FolderPlaceholder(message: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(teakIcons.Folder, null, Modifier.size(40.dp), tint = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Text(message, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}
