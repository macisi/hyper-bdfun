package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.design.HyperAlertDialog
import com.aritxonly.bdfun.design.HyperDialogButton
import com.aritxonly.bdfun.feature.library.application.CollectionSelection
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakTopGlassButton
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.motion.TeakParticleBurstLayer
import com.aritxonly.teakui.motion.TeakParticleBurstState
import com.aritxonly.teakui.motion.rememberTeakParticleBurstState
import com.aritxonly.teakui.navigation.TeakBatchAction
import com.aritxonly.teakui.navigation.TeakBatchActionBar
import com.aritxonly.teakui.navigation.TeakChip
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok

internal val LocalCollectionEditor = staticCompositionLocalOf<CollectionEditor?> { null }

internal class CollectionEditor(val group: Boolean, val particles: TeakParticleBurstState) {
    val selection = CollectionSelection()
    private var delete: (suspend (Long) -> Outcome<Unit>)? = null
    private var onDeleted: (suspend (Set<Long>) -> Unit)? = null

    fun bind(ids: Set<Long>, request: suspend (Long) -> Outcome<Unit>, apply: suspend (Set<Long>) -> Unit) {
        if (selection.state.value.busy) return
        delete = request
        onDeleted = apply
        selection.bind(ids)
    }

    fun begin(id: Long?) = selection.begin(id)
    fun toggle(id: Long) = selection.toggle(id)
    fun toggleAll() = selection.toggleAll()
    fun close() = selection.close()
    fun askDelete() = selection.askDelete()
    fun dismissConfirmation() = selection.dismissConfirmation()

    suspend fun remove() {
        val request = delete ?: return
        val apply = onDeleted ?: return
        val pending = selection.beginRemove() ?: return
        val removed = mutableSetOf<Long>()
        try {
            for (id in pending) {
                when (val result = request(id)) {
                    is Outcome.Success -> removed.add(id)
                    is Outcome.Failure -> {
                        selection.removeFailed(result.error.messageOr("删除失败"))
                        break
                    }
                }
            }
            // 弹窗先退场，再用删除前登记的窗口坐标播放，避免列表重排覆盖锚点。
            removed.forEach(particles::burstRecorded)
            removed.forEach(selection::removeSucceeded)
            if (removed.isNotEmpty()) apply(removed)
            // 部分失败时先让成功项的粒子可见，再提示剩余项的错误。
            if (selection.state.value.active && removed.isNotEmpty()) delay(450L)
        } finally {
            selection.finishRemove()
        }
    }
}

@Composable
internal fun rememberCollectionEditor(group: Boolean): CollectionEditor {
    val particles = rememberTeakParticleBurstState()
    return remember(group, particles) { CollectionEditor(group, particles) }
}

@Composable
internal fun CollectionEditTopButton(cancel: Boolean, editor: CollectionEditor) {
    val tint = teakGlassGlyphColor()
    val size = TeakChromeDefaults.currentTopBarIconSize
    TeakTopGlassButton(onClick = { if (cancel) editor.close() else editor.toggleAll() }) {
        if (cancel) {
            Icon(
                imageVector = teakIcons.Close,
                contentDescription = "取消选择",
                tint = tint,
                modifier = Modifier.size(size),
            )
        } else {
            AppGlyph(
                symbol = MiuixIcons.Symbol.Ok,
                tint = tint,
                size = size,
                contentDescription = "全选或取消全选",
            )
        }
    }
}

@Composable
internal fun CollectionDeleteDock(editor: CollectionEditor) {
    val state by editor.selection.state.collectAsState()
    val allSelected = state.eligible.isNotEmpty() && state.checked == state.eligible
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomEnd,
    ) {
        TeakBatchActionBar(
            visible = state.active,
            selectedCount = state.checked.size,
            actions = listOf(
                TeakBatchAction("all", if (allSelected) "取消全选" else "全选", enabled = !state.busy && state.eligible.isNotEmpty()),
                TeakBatchAction("delete", "删除", enabled = state.checked.isNotEmpty() && !state.busy, danger = true),
                TeakBatchAction("cancel", "取消", enabled = !state.busy),
            ),
            onAction = { action ->
                when (action.key) {
                    "all" -> editor.toggleAll()
                    "delete" -> editor.askDelete()
                    "cancel" -> editor.close()
                }
            },
            modifier = Modifier
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 14.dp),
        )
    }
    CollectionDeleteConfirmation(editor)
}

@Composable
internal fun CollectionDeleteConfirmation(editor: CollectionEditor) {
    val scope = rememberCoroutineScope()
    val state by editor.selection.state.collectAsState()
    BackHandler(state.active && !state.confirming) { editor.close() }
    // 宿主与页面同寿命，不能放在会随删除一起重排、裁剪的懒列表行内。
    TeakParticleBurstLayer(editor.particles)
    val noun = if (editor.group) "分组" else "收藏夹"
    val hint = if (editor.group) "删除分组不会取消关注。" else "其中的收藏记录也会删除，无法恢复。"
    HyperAlertDialog(
        show = state.confirming,
        miuixTitle = "删除选中的${state.checked.size}个${noun}？",
        miuixSummary = state.error ?: hint,
        onDismissRequest = { editor.dismissConfirmation() },
        dismissButton = {
            HyperDialogButton(
                text = "取消",
                enabled = !state.busy,
                onClick = { editor.dismissConfirmation() },
            )
        },
        confirmButton = {
            HyperDialogButton(
                text = if (state.busy) "删除中…" else "删除",
                enabled = !state.busy,
                destructive = true,
                onClick = { if (state.confirming && !state.busy) scope.launch { editor.remove() } },
            )
        },
    )
}

@Composable
internal fun EditableCollectionChips(
    chips: List<TeakChip>,
    selectedKey: Any?,
    eligible: Set<Long>,
    onSelect: (TeakChip) -> Unit,
    delete: suspend (Long) -> Outcome<Unit>,
    onDeleted: suspend (Set<Long>) -> Unit,
    group: Boolean = false,
    inset: Dp = 12.dp,
) {
    val editor = LocalCollectionEditor.current
    if (editor == null || editor.group != group) {
        LibraryChipRow(chips, selectedKey, onSelect, inset)
        return
    }
    val haptics = LocalHapticFeedback.current
    val state by editor.selection.state.collectAsState()
    SideEffect { editor.bind(eligible, delete, onDeleted) }
    LibraryChipRow(
        chips = chips,
        selectedKey = selectedKey,
        onSelect = { chip ->
            if (!state.active) onSelect(chip) else (chip.key as? Long)?.let(editor::toggle)
        },
        inset = inset,
        particles = editor.particles,
        onLongClick = { chip ->
            if (!state.active && eligible.isNotEmpty()) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                editor.begin(chip.key as? Long)
            }
        },
        badge = { chip ->
            val id = chip.key as? Long
            if (state.active && id != null && id in eligible) PillCheck(id in state.checked)
        },
    )
}
