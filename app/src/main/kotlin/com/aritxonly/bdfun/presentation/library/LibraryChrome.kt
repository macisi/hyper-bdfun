package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.supportsAutoContinue
import com.aritxonly.bdfun.feature.library.application.LibraryTopBarMode
import com.aritxonly.bdfun.feature.library.application.libraryPlaybackSource
import com.aritxonly.teakui.TeakMenuItem
import com.aritxonly.teakui.chrome.TeakToolGroup
import com.aritxonly.teakui.chrome.TeakTopGlassButton
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.navigation.TeakBatchAction
import com.aritxonly.teakui.navigation.TeakBatchActionBar
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import top.yukonga.miuix.kmp.basic.Icon

@Composable
internal fun LibraryTopActions(
    menuState: TeakMorphMenuState,
    mode: LibraryTopBarMode = LibraryTopBarMode.Standard,
    onSearch: () -> Unit = {},
    onCreateFolder: () -> Unit = {},
) {
    if (mode == LibraryTopBarMode.FoldersOverview) {
        TeakToolGroup {
            TeakTopGlassButton(onClick = onCreateFolder) {
                AppGlyph(
                    teakIcons.Add,
                    teakGlassGlyphColor(),
                    size = TeakChromeDefaults.currentTopBarIconSize,
                    contentDescription = "新建收藏夹",
                )
            }
        }
        return
    }
    TeakToolGroup {
        TeakTopGlassButton(onClick = onSearch) {
            LibrarySearchGlyph()
        }
        TeakMorphMenuAnchor(menuState) { onClick ->
            TeakTopGlassButton(onClick = onClick) {
                LibraryThreeDotsGlyph()
            }
        }
    }
}

@Composable
internal fun LibraryMorphMenuContent(
    mode: Int,
    dismiss: (after: () -> Unit) -> Unit,
    showFolderManage: Boolean = false,
    canDeleteFolder: Boolean = false,
    onEditFolder: () -> Unit = {},
    onDeleteFolder: () -> Unit = {},
    onScrollTop: () -> Unit = {},
    onToggleBatch: () -> Unit = {},
) {
    val context = LocalContext.current
    var enabled by remember(mode) { mutableStateOf(libraryAutoContinue(context, mode)) }

    if (showFolderManage) {
        TeakMenuItem(text = "编辑收藏夹", onClick = { dismiss(onEditFolder) })
        if (canDeleteFolder) {
            TeakMenuItem(
                text = "删除收藏夹",
                onClick = { dismiss(onDeleteFolder) },
                contentColor = MaterialTheme.colorScheme.error,
            )
        }
    }
    if (libraryPlaybackSource(mode).supportsAutoContinue()) {
        TeakMenuItem(
            text = "自动续播",
            selected = enabled,
            onClick = { dismiss { enabled = !enabled; setLibraryAutoContinue(context, mode, enabled) } },
        )
    }
    TeakMenuItem(
        text = "回到顶部",
        onClick = { dismiss(onScrollTop) },
    )
    TeakMenuItem(
        text = "批量管理",
        onClick = { dismiss(onToggleBatch) },
    )
}

@Composable
internal fun LibraryBatchOverlay(
    visible: Boolean,
    selectedCount: Int,
    canTransfer: Boolean,
    onAction: (String) -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomEnd,
    ) {
        TeakBatchActionBar(
            visible = visible,
            selectedCount = selectedCount,
            actions = buildList {
                add(TeakBatchAction("all", "全选"))
                add(TeakBatchAction("delete", "删除", enabled = selectedCount > 0, danger = true))
                if (canTransfer) {
                    add(TeakBatchAction("move", "移动到", enabled = selectedCount > 0))
                    add(TeakBatchAction("copy", "复制到", enabled = selectedCount > 0))
                }
                add(TeakBatchAction("cancel", "取消"))
            },
            onAction = { onAction(it.key) },
            modifier = Modifier
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 14.dp),
        )
    }
}

@Composable
internal fun LibrarySearchGlyph() {
    Icon(
        imageVector = teakIcons.Search,
        contentDescription = "搜索",
        tint = teakGlassGlyphColor(),
        modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize),
    )
}

@Composable
internal fun LibraryThreeDotsGlyph() {
    Icon(
        imageVector = teakIcons.More,
        contentDescription = "更多",
        tint = teakGlassGlyphColor(),
        modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize),
    )
}
