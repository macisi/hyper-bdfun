package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.FavoriteFolderTitlePolicy
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.kyant.shapes.Capsule

@Composable
internal fun FavoritePanel(
    info: FullscreenPlayerInfo,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("选择收藏夹", onClose)
        Spacer(Modifier.height(8.dp))
        if (info.loggedIn) {
            Text(
                text = if (info.folderIds.isEmpty()) "点按收藏夹即可收藏，可多选"
                else "已选 ${info.folderIds.size} 个收藏夹",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            FavoriteCreateSection(info, accentColor, actions.onCreateFolder)
            Spacer(Modifier.height(8.dp))
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (info.folders.isEmpty()) {
                item("placeholder") {
                    Text(
                        text = when {
                            !info.loggedIn -> "登录后可选择收藏夹"
                            info.foldersLoading -> "正在读取收藏夹…"
                            else -> "还没有收藏夹，先在上方新建一个"
                        },
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                }
            } else {
                items(info.folders, key = { it.id }) { folder ->
                    FavoriteFolderOption(
                        folder = folder,
                        checked = info.folderIds.contains(folder.id),
                        pending = info.pendingFolder == folder.id,
                        enabled = info.pendingFolder == null && !info.creatingFolder,
                        accentColor = accentColor,
                        onToggleFolder = actions.onToggleFolder,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(Capsule())
                .background(Color.White.copy(alpha = 0.15f))
                .clickable(interactionSource = null, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Text("完成", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Normal)
        }
    }
}

@Composable
private fun FavoriteCreateSection(
    info: FullscreenPlayerInfo,
    accentColor: Color,
    onCreateFolder: (String, Boolean) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val titleState = rememberTextFieldState()
    var isPublic by remember { mutableStateOf(false) }
    LaunchedEffect(info.lastCreatedFolderId) {
        if (info.lastCreatedFolderId != null) {
            expanded = false
            titleState.clearText()
            isPublic = false
        }
    }
    if (expanded) {
        FavoriteCreateEditor(
            titleState = titleState,
            isPublic = isPublic,
            creating = info.creatingFolder,
            accentColor = accentColor,
            onPublicChange = { isPublic = it },
            onCancel = {
                if (!info.creatingFolder) {
                    expanded = false
                    titleState.clearText()
                    isPublic = false
                }
            },
            onSubmit = {
                val name = titleState.text.toString().trim()
                if (!info.creatingFolder && name.isNotEmpty()) onCreateFolder(name, isPublic)
            },
        )
    } else {
        FavoriteCreateEntry(enabled = !info.creatingFolder, onClick = { expanded = true })
    }
}

@Composable
private fun FavoriteCreateEntry(enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(teakIcons.Add, Color.White, size = 14.dp)
        Spacer(Modifier.width(6.dp))
        Text("新建收藏夹", color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun FavoriteCreateEditor(
    titleState: TextFieldState,
    isPublic: Boolean,
    creating: Boolean,
    accentColor: Color,
    onPublicChange: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    val canSubmit = !creating && titleState.text.isNotBlank()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                state = titleState,
                enabled = !creating,
                inputTransformation = InputTransformation.maxLengthReject(FavoriteFolderTitlePolicy.MAX_LENGTH),
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = SolidColor(accentColor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { if (canSubmit) onSubmit() },
                modifier = Modifier.weight(1f),
                decorator = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(HyperCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (titleState.text.isEmpty()) {
                            Text("收藏夹名称", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp)
                        }
                        inner()
                    }
                },
            )
            Text(
                text = if (creating) "创建中…" else "创建",
                color = if (canSubmit) accentColor else Color.White.copy(alpha = 0.35f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable(enabled = canSubmit, onClick = onSubmit)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .border(
                        width = 1.5.dp,
                        color = if (isPublic) accentColor else Color.White.copy(alpha = 0.5f),
                        shape = CircleShape,
                    )
                    .background(if (isPublic) accentColor else Color.Transparent)
                    .clickable(enabled = !creating) { onPublicChange(!isPublic) },
                contentAlignment = Alignment.Center,
            ) {
                if (isPublic) CheckGlyph()
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = "公开收藏夹",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                modifier = Modifier.clickable(enabled = !creating) { onPublicChange(!isPublic) },
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "取消",
                color = Color.White.copy(alpha = if (creating) 0.3f else 0.6f),
                fontSize = 12.sp,
                modifier = Modifier.clickable(enabled = !creating, onClick = onCancel)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun FavoriteFolderOption(
    folder: FavoriteFolder,
    checked: Boolean,
    pending: Boolean,
    enabled: Boolean,
    accentColor: Color,
    onToggleFolder: (Long) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .clickable(enabled = enabled) { onToggleFolder(folder.id) }
            .padding(vertical = 11.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.title,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.6f),
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = when {
                    pending -> "正在保存…"
                    checked -> "${folder.count} 个内容 · 已收藏"
                    else -> "${folder.count} 个内容"
                },
                color = if (pending) accentColor else Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
            )
        }
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .border(
                    width = 1.5.dp,
                    color = if (checked) accentColor else Color.White.copy(alpha = 0.5f),
                    shape = CircleShape,
                )
                .background(if (checked) accentColor else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                CheckGlyph()
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.6.dp)
            .background(Color.White.copy(alpha = 0.08f)),
    )
}
