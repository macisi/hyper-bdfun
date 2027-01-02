package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.feature.comment.application.CommentSessionEffect
import com.aritxonly.bdfun.feature.comment.application.CommentSubmitRequest
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import kotlinx.coroutines.launch

@Composable
internal fun CommentPageEffects(
    runtime: CommentPageRuntime,
    layout: CommentScreenLayout,
    commentSectionIndex: Int,
    bindHostComposer: Boolean = true,
) {
    LaunchedEffect(runtime.session) { runtime.session.start() }
    LaunchedEffect(runtime.session, layout.playerFullscreen) {
        runtime.session.onFullscreenChanged(layout.playerFullscreen)
    }
    val emotes = LocalRichTextDependencies.current.emotes
    LaunchedEffect(Unit) { emotes.ensure() }
    CommentPaginationEffect(runtime)
    val sectionScrollOffset = with(LocalDensity.current) {
        if (layout.immersiveStatusBar) -(TeakChromeDefaults.TopBarHeight - 8.dp).roundToPx() else 0
    }
    CommentSessionEffectsCollector(runtime, commentSectionIndex, sectionScrollOffset)
    if (bindHostComposer) {
        CommentSenderEffect(runtime)
        if (!layout.playerFullscreen) CommentFocusEffect(runtime)
    }
}

@Composable
private fun CommentSessionEffectsCollector(
    runtime: CommentPageRuntime,
    sectionIndex: Int,
    sectionScrollOffset: Int,
) {
    val latestIndex by rememberUpdatedState(sectionIndex)
    val latestOffset by rememberUpdatedState(sectionScrollOffset)
    LaunchedEffect(runtime.session) {
        runtime.session.effects.collect { effect ->
            when (effect) {
                is CommentSessionEffect.ShowToast -> runtime.context.showToast(effect.message)
                is CommentSessionEffect.BurstParticle -> runtime.menu.particle?.burstRecorded(effect.rpid)
                CommentSessionEffect.DismissMenu -> runtime.menu.hide()
                is CommentSessionEffect.FlashMain -> runtime.flashComment(effect.rpid)
                is CommentSessionEffect.ScrollMainToHeaderAndFlash -> runtime.scope.launch {
                    runtime.listState.animateScrollToItem(latestIndex, latestOffset)
                    runtime.flashComment(effect.rpid)
                }
                is CommentSessionEffect.ScrollMainToIndexAndFlash -> runtime.scope.launch {
                    try {
                        runtime.listState.animateScrollToItem(latestIndex + effect.index + 1)
                    } finally {
                        runtime.flashComment(effect.rpid)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentPaginationEffect(runtime: CommentPageRuntime) {
    val state by key(runtime.session) { runtime.session.state.collectAsStateWithLifecycle() }
    val listState = runtime.listState
    // 键里不再带 items.size/end：否则每翻一页都会重启 snapshotFlow，
    // 首帧还会重复触发一次加载判断；最新页码/结束态由 shouldLoadMoreMain 在读时判断。
    LaunchedEffect(runtime.session, listState, state.main.query.sortHot) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.collect { (last, count) ->
            if (runtime.session.shouldLoadMoreMain(last, count)) runtime.session.loadMoreMain()
        }
    }
}

@Composable
private fun CommentSenderEffect(runtime: CommentPageRuntime) {
    val request = runtime.request
    val page = runtime.page
    DisposableEffect(runtime) {
        if (request.commentType == 1) page.aid = request.aid
        val sender: suspend (String, String?, Boolean, Map<String, Long>) -> Boolean = { text, pictures, syncToDynamic, selectedMentions ->
            runtime.session.submitReply(
                CommentSubmitRequest(
                    text = text,
                    pictures = pictures,
                    syncToDynamic = syncToDynamic,
                    selectedMentions = selectedMentions,
                    targetName = page.replyTarget.name,
                    targetMid = page.replyTarget.mid,
                    targetRoot = page.replyTarget.root,
                    targetParent = page.replyTarget.parent,
                ),
            )
        }
        page.commentSender = sender
        onDispose { if (page.commentSender === sender) page.commentSender = null }
    }
}

@Composable
private fun CommentFocusEffect(runtime: CommentPageRuntime) {
    val root = runtime.request.focusRootRpid
    val target = runtime.request.focusTargetRpid
    if (root <= 0L) return
    LaunchedEffect(runtime.session, root, target) {
        runtime.session.focusComment(root, target)
    }
}
