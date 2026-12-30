package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.feature.comment.application.CommentSession
import com.aritxonly.bdfun.feature.comment.application.CommentThreadSessionState
import com.aritxonly.teakui.theme.LocalTeakPredictiveBackEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun CommentThreadEffects(
    session: CommentSession,
    transient: CommentThreadPresentationStateHolder,
    listState: LazyListState,
    flash: (Long) -> Unit,
    thread: CommentThreadSessionState,
    target: CommentItem,
    navigation: CommentThreadNavigation,
) {
    val allReplies = thread.replies
    val end = thread.end
    val loading = thread.loading
    val focusRpid = thread.focusRpid
    // 返回键：输入框打开时先交给页面 composer 处理（它注册得更早、优先级更低），
    // 只有没在回复时才由这里关闭展开页。
    BindCommentThreadPredictiveBack(transient, thread.visible, navigation)

    LaunchedEffect(session, listState, target.rpid, allReplies.size, end, loading) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.collect { (last, count) ->
            if (!end && !loading && allReplies.isNotEmpty() && last >= count - 1) {
                navigation.onLoadMore()
            }
        }
    }

    // 消息页定位到楼中楼：回复列表里找到这条就直接滚过去。
    LaunchedEffect(thread.visible, session, target.rpid, focusRpid, allReplies.size, loading, end) {
        if (!thread.visible) {
            transient.consumedFocusRpid = 0L
            return@LaunchedEffect
        }
        if (focusRpid <= 0L || transient.consumedFocusRpid == focusRpid) return@LaunchedEffect
        val index = allReplies.indexOfFirst { it.rpid == focusRpid }
        if (index >= 0) {
            transient.consumedFocusRpid = focusRpid
            // 闪灰放在 finally：滚动期间 allReplies/loading 变化会让这个 effect 重启，
            // 先把“已消费”写掉再滚，闪灰必须无条件执行，否则就会出现偶发不闪。
            try {
                // 前面有「原评论」和「共 N 条评论」两个 item。
                runCatching { listState.animateScrollToItem(threadListKeys(allReplies).indexOf(focusRpid)) }
                    .getOrElse { if (it is CancellationException) throw it }
            } finally {
                flash(focusRpid)
            }
        } else if (!end && !loading) {
            navigation.onLoadMore()
        } else if (end && !loading) {
            // 目标回复确实不在列表里（已删除/被折叠）：至少闪一下它所在的根评论楼。
            transient.consumedFocusRpid = focusRpid
            flash(target.rpid)
        }
    }

    val currentReplies by rememberUpdatedState(allReplies)
    LaunchedEffect(session, thread.localRevision) {
        val latestLocalRpid = thread.latestLocalRpid
        if (thread.localRevision == 0L || latestLocalRpid <= 0L) return@LaunchedEffect
        val reply = snapshotFlow { currentReplies.firstOrNull { it.rpid == latestLocalRpid } }
            .first { it != null } ?: return@LaunchedEffect
        if (shouldScrollToLocalThreadReply(reply, target.rpid)) {
            val index = threadListKeys(currentReplies).indexOf(latestLocalRpid)
            try { listState.animateScrollToItem(index) } finally { flash(latestLocalRpid) }
        } else {
            flash(latestLocalRpid)
        }
    }

    LaunchedEffect(thread.visible, target.rpid) {
        if (thread.visible && focusRpid <= 0L) listState.scrollToItem(0)
    }
}

@Composable
private fun BindCommentThreadPredictiveBack(
    transient: CommentThreadPresentationStateHolder,
    visible: Boolean,
    navigation: CommentThreadNavigation,
) {
    val page = LocalVideoPageState.current
    val backScope = rememberCoroutineScope()
    LaunchedEffect(visible) {
        if (visible) transient.backProgress = 0f
    }
    val backEnabled = visible && !page.replyEditing && page.replyTarget.name == null
    if (LocalTeakPredictiveBackEnabled.current) {
        PredictiveBackHandler(enabled = backEnabled) { events ->
            try {
                events.collect { transient.backProgress = it.progress.coerceIn(0f, 1f) }
                transient.consumedFocusRpid = 0L
                navigation.onDismiss()
            } catch (cancelled: CancellationException) {
                backScope.launch {
                    val start = transient.backProgress
                    if (start > 0f) {
                        animate(start, 0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)) { v, _ ->
                            transient.backProgress = v
                        }
                        transient.backProgress = 0f
                    }
                }
                throw cancelled
            }
        }
    } else {
        BackHandler(enabled = backEnabled) {
            transient.consumedFocusRpid = 0L
            navigation.onDismiss()
        }
    }
}
