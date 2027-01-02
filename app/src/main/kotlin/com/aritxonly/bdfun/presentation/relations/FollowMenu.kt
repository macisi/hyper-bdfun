package com.aritxonly.bdfun.ui

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.FollowSettings
import com.aritxonly.bdfun.core.model.user.FollowingGroup
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderOption
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderSheet
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderSheetUiState
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalGroupsChanged = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
internal fun followMenu(mid: Long, followed: Boolean, toggle: () -> Unit): () -> Unit {
    var mounted by remember(mid) { mutableStateOf(false) }
    var open by remember(mid) { mutableStateOf(false) }
    if (open && !mounted) SideEffect { mounted = true }
    if (mounted) key(mid) {
        FollowOptions(
            show = open,
            mid = mid,
            followed = followed,
            toggle = toggle,
            onDismiss = { open = false },
        )
    }
    return { open = true }
}

@Composable
private fun FollowOptions(
    show: Boolean,
    mid: Long,
    followed: Boolean,
    toggle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dependencies = LocalCollectionDependencies.current
    val groups = dependencies.groups
    val groupsChanged = LocalGroupsChanged.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var grouping by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf<FollowSettings?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var autoFollowing by remember { mutableStateOf(false) }

    LaunchedEffect(show, followed, retry) {
        if (!show || autoFollowing) return@LaunchedEffect
        settings = null; error = null
        if (followed) when (val result = groups.settings(mid)) {
            is Outcome.Success -> settings = result.value
            is Outcome.Failure -> error = result.error.messageOr("读取失败")
        }
    }
    LaunchedEffect(show) { if (!show) grouping = false }
    val message: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    val ensureFollowed: suspend () -> String? = {
        ensureFollowedResult(followed, mid, dependencies.followActions, toggle, groupsChanged,
            setAuto = { autoFollowing = it }, onSynced = { settings = FollowSettings(false, emptySet()) })
    }
    val special = settings?.special == true
    val ready = !followed || settings != null
    HyperWindowBottomSheet(
        show = show, title = "关注选项", maxBodyHeight = 360.dp, allowDismiss = !busy,
        enableWindowDim = true, onDismissRequest = { if (!busy) onDismiss() },
        startAction = {
            TeakIconButton(onClick = { if (!busy) onDismiss() }, enabled = !busy) { Icon(teakIcons.Close, "关闭") }
        },
    ) { padding ->
        FollowOptionsBody(
            padding = padding, followed = followed, special = special, ready = ready,
            busy = busy, loading = followed && settings == null, error = error,
            onToggleFollow = { onDismiss(); toggle() },
            onToggleSpecial = {
                busy = true
                scope.launch {
                    try {
                        toggleSpecialFollow(mid, special, groups, ensureFollowed, groupsChanged, message, onDismiss)
                    } finally { busy = false }
                }
            },
            onOpenGroups = { grouping = true },
            onRetry = { retry++ },
        )
    }
    GroupPicker(
        show = show && grouping, mid = mid, initial = settings?.groupIds.orEmpty(),
        ensureFollowed = ensureFollowed, onDismiss = { grouping = false },
        onSaved = { groupsChanged(); grouping = false; onDismiss(); message("分组已保存") },
    )
}

private suspend fun ensureFollowedResult(
    followed: Boolean,
    mid: Long,
    followActions: com.aritxonly.bdfun.feature.relations.application.FollowActions,
    toggle: () -> Unit,
    groupsChanged: () -> Unit,
    setAuto: (Boolean) -> Unit,
    onSynced: () -> Unit,
): String? {
    if (followed) return null
    setAuto(true)
    return try {
        when (val result = followActions.ensureFollowed(mid) { toggle() }) {
            is Outcome.Success -> { onSynced(); groupsChanged(); null }
            is Outcome.Failure -> result.error.messageOr("关注失败")
        }
    } finally { setAuto(false) }
}

private suspend fun toggleSpecialFollow(
    mid: Long,
    special: Boolean,
    groups: com.aritxonly.bdfun.core.domain.FollowGroupRepository,
    ensureFollowed: suspend () -> String?,
    groupsChanged: () -> Unit,
    message: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!special) ensureFollowed()?.let { message(it); return }
    when (val result = groups.setSpecial(mid, !special)) {
        is Outcome.Success -> {
            groupsChanged()
            message(if (special) "已取消特别关注" else "已加入特别关注")
            onDismiss()
        }
        is Outcome.Failure -> message(result.error.messageOr("设置失败"))
    }
}

@Composable
private fun FollowOptionsBody(
    padding: androidx.compose.foundation.layout.PaddingValues,
    followed: Boolean,
    special: Boolean,
    ready: Boolean,
    busy: Boolean,
    loading: Boolean,
    error: String?,
    onToggleFollow: () -> Unit,
    onToggleSpecial: () -> Unit,
    onOpenGroups: () -> Unit,
    onRetry: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(padding)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FollowOption(busy, if (followed) "取消关注" else "关注", danger = followed, action = onToggleFollow)
        FollowOption(busy, if (special) "取消特别关注" else "加入特别关注", ready, primary = !special, action = onToggleSpecial)
        FollowOption(busy, "设置分组", ready, action = onOpenGroups)
        if (followed && error != null) {
            Text(
                "$error，点击重试",
                color = colors.primary,
                fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onRetry).padding(horizontal = 8.dp, vertical = 6.dp),
            )
        } else if (loading) {
            Text(
                "正在读取关注信息…",
                color = colors.onSurfaceVariantSummary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun FollowOption(
    busy: Boolean,
    title: String,
    enabled: Boolean = true,
    danger: Boolean = false,
    primary: Boolean = false,
    action: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val background = if (enabled && primary) colors.primary else hyperSheetCardColor()
    val textColor = when {
        !enabled -> colors.disabledOnSurface
        danger -> MaterialTheme.colorScheme.error
        primary -> colors.onPrimary
        else -> colors.onSurface
    }
    Text(
        title,
        textAlign = TextAlign.Center,
        color = textColor,
        modifier = Modifier
            .fillMaxWidth()
            .squircleSurface(background, 20.dp)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = action)
            .padding(16.dp),
    )
}

@Composable
private fun GroupPicker(
    show: Boolean,
    mid: Long,
    initial: Set<Long>,
    ensureFollowed: suspend () -> String?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val store = LocalCollectionDependencies.current.groups
    val activity = LocalActivity.current as? VideoActivity
    val page = if (activity != null) LocalVideoPageState.current else null
    val videoHeight = rememberVideoSheetMaxHeight(
        playerBottomPx = page?.playerBottomPx ?: 0f,
        fullscreen = (page?.playerBottomPx ?: 0f) <= 0f,
    )
    val groupsChanged = LocalGroupsChanged.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf(emptyList<FollowingGroup>()) }
    var selected by remember { mutableStateOf(initial) }
    var creating by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(show) {
        if (show) {
            loading = true
            selected = initial
            error = null
            when (val result = store.groups()) {
                is Outcome.Success -> groups = result.value.filter { it.id > 0 }
                is Outcome.Failure -> error = result.error.messageOr("分组加载失败，请重新打开")
            }
            loading = false
        } else {
            creating = false
        }
    }

    FavoriteFolderSheet(
        show = show,
        state = FavoriteFolderSheetUiState(
            title = "设置分组",
            description = error ?: "可选择多个分组，取消全部勾选可移回默认分组",
            folders = groups.map { FavoriteFolderOption(it.id, it.name, it.count, it.id in selected, "人") },
            loading = loading,
            pendingFolderId = if (saving) -1L else null,
            loadingMessage = "正在加载…",
            emptyMessage = "还没有自定义分组",
        ),
        onDismiss = onDismiss,
        onSelect = { id -> selected = if (id in selected) selected - id else selected + id },
        createLabel = "新建分组",
        maxBodyHeight = videoHeight.takeIf { activity != null },
        onCreate = { creating = true },
        onConfirm = {
            if (selected == initial) onDismiss()
            else if (!saving) {
                saving = true
                scope.launch {
                    try {
                        val ids = selected
                        ensureFollowed()?.let { error = it; return@launch }
                        when (val result = store.setGroups(mid, ids)) {
                            is Outcome.Success -> onSaved()
                            is Outcome.Failure -> error = result.error.messageOr("分组保存失败")
                        }
                    } finally {
                        saving = false
                    }
                }
            }
        },
    )
    CreateFollowGroupSheet(show && creating, onDismiss = { creating = false }) { id, name ->
        groupsChanged()
        groups = groups + FollowingGroup(id, name, 0)
        selected = selected + id
    }
}
