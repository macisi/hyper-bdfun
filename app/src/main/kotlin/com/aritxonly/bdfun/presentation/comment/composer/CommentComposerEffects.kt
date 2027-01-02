package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import com.aritxonly.bdfun.feature.comment.application.CommentComposerStateHolder
import com.aritxonly.bdfun.input.DismissOnBlank
import com.aritxonly.teakui.chrome.TeakMotion
import kotlinx.coroutines.delay

@Composable
internal fun CommentComposerEffects(
    page: VideoPagePresentationState, controller: CommentComposerStateHolder, actions: CommentComposerActions,
    imagePickerOpen: Boolean,
) {
    // 先消费请求，延迟聚焦期间不要改动 key；保留原 60ms 和重复请求幂等规则。
    LaunchedEffect(controller, page.requestReplyFocus) {
        val tick = page.requestReplyFocus
        if (tick == 0 || tick == page.consumedReplyFocus) return@LaunchedEffect
        page.consumedReplyFocus = tick
        delay(60)
        actions.focusReply()
    }
    LaunchedEffect(controller, page.dismissReply) {
        val tick = page.dismissReply
        if (tick == 0 || tick == page.consumedDismissReply) return@LaunchedEffect
        page.consumedDismissReply = tick
        // 点空白处和返回键都先收起展开的输入框。
        actions.exit()
    }
    // 按回复对象记忆草稿（issue #144）：同一个视频里给 A 打了一半，转去回 B 再回来回 A，
    // 输入框要把上次对 A 写的内容捞回来。
    val targetName = page.replyTarget.name
    val targetMid = page.replyTarget.mid
    val targetRoot = page.replyTarget.root
    val targetParent = page.replyTarget.parent
    LaunchedEffect(controller, targetName, targetMid, targetRoot, targetParent) {
        controller.bindTarget(if (targetName != null) "$targetRoot:$targetParent:$targetMid" else "root")
    }
    // 所有收起入口（空白点击、返回键、键盘被返回键收起）都只发这一个请求，
    // 由上面的 LaunchedEffect 统一执行 exit()，动画和收尾时序不会分叉。
    val requestExit: () -> Unit = { page.dismissReply++ }
    ComposerImeDismissEffect(page.replyEditing, page.replyAuxiliary || imagePickerOpen, requestExit)
    // 提交时保留手势位置，直到 IME 退场，避免面板先回弹再跟随键盘下移。
    val motion = rememberCommentThreadProgress(true, TeakMotion.enabled)
    val preview = TeakMotion.enabled && com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.predictiveBackEnabled
    val density = LocalDensity.current
    val docked = WindowInsets.ime.getBottom(density) > WindowInsets.navigationBars.getBottom(density)
    var committed by remember { mutableStateOf(false) }
    LaunchedEffect(committed, page.replyEditing, docked) {
        if (committed && !page.replyEditing && !docked) {
            committed = false
            motion.reset()
        }
    }
    val progress = motion.value.takeIf { motion.dragging || it < .999f }
    SideEffect { page.replyBackProgress = progress }
    FingerBackHandler(
        enabled = (page.replyEditing || page.replyTarget.name != null) && !imagePickerOpen,
        onPreview = { if (preview && page.replyEditing) motion.preview(it) },
        onCancel = motion::release,
        onCommit = {
            committed = motion.dragging
            requestExit()
        },
    )
    DismissOnBlank(page.replyEditing && !imagePickerOpen) { requestExit() }
    DisposableEffect(controller, page) { onDispose { page.replyEditing = false; page.replyBackProgress = null } }
}
