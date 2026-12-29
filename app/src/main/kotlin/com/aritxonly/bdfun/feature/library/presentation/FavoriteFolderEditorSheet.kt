package com.aritxonly.bdfun.feature.library.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.FavoriteFolderIntroPolicy
import com.aritxonly.bdfun.core.domain.FavoriteFolderTitlePolicy
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.design.HyperAlertDialog
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.ui.FavoriteEditorTarget
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.modal.SheetHeight
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 退场动画期间仍保留上一次打开的编辑目标，避免标题和表单在收起途中跳变。 */
private class LastEditorTarget {
    var value: FavoriteEditorTarget? = null
}

/** 新建/编辑表单草稿 StateHolder：集中持有可恢复状态，避免配置变更丢失输入。 */
@Stable
private class FavoriteFolderEditorDraft(
    initialTitle: String,
    initialIntro: String,
    initialPublic: Boolean,
    initialConfirmDelete: Boolean = false,
) {
    var title by mutableStateOf(initialTitle)
    var intro by mutableStateOf(initialIntro)
    var isPublic by mutableStateOf(initialPublic)
    var confirmDelete by mutableStateOf(initialConfirmDelete)

    companion object {
        val Saver: Saver<FavoriteFolderEditorDraft, List<Any>> = Saver(
            save = { listOf(it.title, it.intro, it.isPublic, it.confirmDelete) },
            restore = {
                FavoriteFolderEditorDraft(
                    initialTitle = it[0] as String,
                    initialIntro = it[1] as String,
                    initialPublic = it[2] as Boolean,
                    initialConfirmDelete = it[3] as Boolean,
                )
            },
        )
    }
}

/**
 * 新建 / 编辑收藏夹的分组表单：名称、简介、公开范围与删除都在同一张 Miuix 卡片组里。
 * [session] 每次打开递增，用于重置表单，不随忙碌状态变化。
 */
@Composable
internal fun FavoriteFolderEditorSheet(
    show: Boolean,
    target: FavoriteEditorTarget?,
    session: Int,
    busy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (title: String, intro: String, isPublic: Boolean) -> Unit,
    onEdit: (folder: FavoriteFolder, title: String, intro: String, isPublic: Boolean) -> Unit,
    onDelete: (folder: FavoriteFolder) -> Unit,
) {
    val holder = remember { LastEditorTarget() }
    if (target != null) holder.value = target
    val editor = target ?: holder.value
    val folder = (editor as? FavoriteEditorTarget.Edit)?.folder
    val draft = rememberSaveable(session, saver = FavoriteFolderEditorDraft.Saver) {
        FavoriteFolderEditorDraft(folder?.title ?: "", folder?.intro ?: "", folder?.isPublic ?: true)
    }
    val canSubmit = !busy && editor != null && draft.title.isNotBlank()
    val sheetMaxHeight = when {
        editor is FavoriteEditorTarget.Edit && !editor.folder.isDefault -> 504.dp
        editor is FavoriteEditorTarget.Edit -> 464.dp
        else -> 444.dp
    }
    HyperWindowBottomSheet(
        show = show,
        title = if (editor is FavoriteEditorTarget.Edit) "编辑收藏夹" else "新建收藏夹",
        onDismissRequest = { if (!busy) onDismiss() },
        allowDismiss = !busy,
        sheetHeight = SheetHeight.MEDIUM,
        maxBodyHeight = sheetMaxHeight,
        enableWindowDim = true,
        contentFadeHeight = 12.dp,
        startAction = {
            TeakIconButton(onClick = { if (!busy) onDismiss() }, enabled = !busy) {
                Icon(teakIcons.Close, "关闭")
            }
        },
        endAction = {
            EditorDoneButton(editor is FavoriteEditorTarget.Edit, busy, canSubmit) {
                when (editor) {
                    is FavoriteEditorTarget.Edit -> onEdit(editor.folder, draft.title, draft.intro, draft.isPublic)
                    FavoriteEditorTarget.Create -> onCreate(draft.title, draft.intro, draft.isPublic)
                    null -> Unit
                }
            }
        },
    ) { padding ->
        if (editor != null) {
            EditorFormBody(
                editor = editor, title = draft.title, intro = draft.intro, isPublic = draft.isPublic, busy = busy,
                onTitleChange = { if (it.length <= FavoriteFolderTitlePolicy.MAX_LENGTH) draft.title = it },
                onIntroChange = { draft.intro = it.take(FavoriteFolderIntroPolicy.MAX_LENGTH) },
                onPublicChange = { draft.isPublic = it },
                onRequestDelete = { draft.confirmDelete = true },
                padding = padding,
            )
        }
    }
    FavoriteFolderDeleteDialog(
        show = draft.confirmDelete && editor is FavoriteEditorTarget.Edit && !editor.folder.isDefault,
        folder = folder,
        busy = busy,
        onDismiss = { if (!busy) draft.confirmDelete = false },
        onConfirm = { draft.confirmDelete = false; if (folder != null && !busy) onDelete(folder) },
    )
}

@Composable
private fun EditorFormBody(
    editor: FavoriteEditorTarget,
    title: String,
    intro: String,
    isPublic: Boolean,
    busy: Boolean,
    onTitleChange: (String) -> Unit,
    onIntroChange: (String) -> Unit,
    onPublicChange: (Boolean) -> Unit,
    onRequestDelete: () -> Unit,
    padding: PaddingValues,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
            .padding(
                start = 20.dp, end = 20.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 8.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EditorNameCard(title, busy, onTitleChange)
        EditorIntroCard(intro, busy, onIntroChange)
        EditorPublicCard(isPublic, busy, onPublicChange)
        if (editor is FavoriteEditorTarget.Edit) {
            if (editor.folder.isDefault) {
                Text(
                    "默认收藏夹不支持删除",
                    color = colors.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            } else {
                Box(
                    Modifier.fillMaxWidth()
                        .squircleSurface(colors.surface, 20.dp)
                        .clickable(enabled = !busy, onClick = { if (!busy) onRequestDelete() })
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "删除收藏夹",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorNameCard(title: String, busy: Boolean, onTitleChange: (String) -> Unit) {
    val colors = MiuixTheme.colorScheme
    EditorFieldCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.width(56.dp)) {
                Text("名称", color = colors.onSurface, fontSize = 15.sp)
                Text("*", color = MaterialTheme.colorScheme.error, fontSize = 15.sp)
            }
            BasicTextField(
                value = title,
                onValueChange = { if (!busy) onTitleChange(it) },
                enabled = !busy,
                singleLine = true,
                textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (title.isEmpty()) {
                            Text("输入收藏夹名称", color = colors.onSurfaceVariantSummary, fontSize = 15.sp)
                        }
                        inner()
                    }
                },
            )
            Text(
                "${title.length}/${FavoriteFolderTitlePolicy.MAX_LENGTH}",
                color = colors.onSurfaceVariantSummary,
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
private fun EditorIntroCard(intro: String, busy: Boolean, onIntroChange: (String) -> Unit) {
    val colors = MiuixTheme.colorScheme
    EditorFieldCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("简介", color = colors.onSurface, fontSize = 15.sp)
            BasicTextField(
                value = intro,
                onValueChange = { if (!busy) onIntroChange(it) },
                enabled = !busy,
                textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp, lineHeight = 22.sp),
                cursorBrush = SolidColor(colors.primary),
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box {
                        if (intro.isEmpty()) {
                            Text("可填写简介（选填）", color = colors.onSurfaceVariantSummary, fontSize = 15.sp)
                        }
                        inner()
                    }
                },
            )
            Text(
                "${intro.length}/${FavoriteFolderIntroPolicy.MAX_LENGTH}",
                color = colors.onSurfaceVariantSummary,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

@Composable
private fun EditorPublicCard(isPublic: Boolean, busy: Boolean, onPublicChange: (Boolean) -> Unit) {
    val colors = MiuixTheme.colorScheme
    EditorFieldCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("公开收藏夹", color = colors.onSurface, fontSize = 15.sp)
                Text("关闭时仅自己可见", color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
            }
            Switch(checked = isPublic, onCheckedChange = { if (!busy) onPublicChange(it) }, enabled = !busy)
        }
    }
}

@Composable
private fun EditorDoneButton(isEdit: Boolean, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    MiuixTextButton(
        text = when {
            busy && isEdit -> "保存中…"
            busy -> "创建中…"
            else -> "完成"
        },
        onClick = onClick,
        enabled = enabled,
        minHeight = 36.dp,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = ButtonDefaults.textButtonColors(
            color = colors.primary,
            disabledColor = colors.surfaceContainerHigh,
            textColor = colors.onPrimary,
            disabledTextColor = colors.disabledOnSurface,
        ),
    )
}

@Composable
private fun EditorFieldCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .squircleSurface(MiuixTheme.colorScheme.surface, 20.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        content = content,
    )
}

/** 删除收藏夹的二次确认；详情菜单与编辑表单共用同一份文案与按钮。 */
@Composable
internal fun FavoriteFolderDeleteDialog(
    show: Boolean,
    folder: FavoriteFolder?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    HyperAlertDialog(
        show = show,
        onDismissRequest = { if (!busy) onDismiss() },
        miuixTitle = "删除收藏夹？",
        miuixSummary = if (folder == null) "" else
            "「${folder.title}」中的 ${folder.count} 个收藏会一并移除，且不可恢复。",
        confirmButton = {
            MiuixTextButton(
                text = "删除",
                onClick = onConfirm,
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                cornerRadius = 20.dp,
                colors = ButtonDefaults.textButtonColors(
                    color = colors.secondaryContainer.copy(alpha = 0.85f),
                    disabledColor = colors.secondaryContainer.copy(alpha = 0.5f),
                    textColor = MaterialTheme.colorScheme.error,
                    disabledTextColor = colors.disabledOnSurface,
                ),
            )
        },
        dismissButton = {
            MiuixTextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                cornerRadius = 20.dp,
                colors = ButtonDefaults.textButtonColors(
                    color = colors.secondaryContainer.copy(alpha = 0.85f),
                    disabledColor = colors.secondaryContainer.copy(alpha = 0.5f),
                    textColor = colors.onSecondaryContainer,
                    disabledTextColor = colors.disabledOnSurface,
                ),
            )
        },
    )
}
