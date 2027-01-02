package com.aritxonly.bdfun.ui

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.feature.comment.application.CommentSession
import com.aritxonly.bdfun.feature.comment.application.CommentSessionDependencies
import com.aritxonly.bdfun.feature.comment.application.CommentSessionRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun shouldForwardReplyToHost(sessionActive: Boolean, bindHostComposer: Boolean): Boolean =
    sessionActive && bindHostComposer

internal class CommentPageRuntime(
    val request: CommentScreenRequest,
    val session: CommentSession,
    val ui: CommentPagePresentationStateHolder,
    val page: VideoPagePresentationState,
    val menu: CommentMenuStateHolder,
    val listState: LazyListState,
    val scope: CoroutineScope,
    val context: Context,
    val bindHostComposer: Boolean = true,
) {
    /** 定位/发送成功后闪一下灰：与设置页按压同款，900ms 后清掉高亮。 */
    fun flashComment(rpid: Long) {
        ui.highlightRpid = rpid
        ui.flashSeq++
        scope.launch {
            delay(900)
            if (ui.highlightRpid == rpid) ui.highlightRpid = 0L
        }
    }

    fun startReply(target: CommentItem) {
        if (!session.isActive) return
        if (!guardHostReplyComposer()) return
        val root = if (target.root > 0) target.root else target.rpid
        page.replyTarget.set(target.uname, target.mid, root, target.rpid, target.message)
        page.requestReplyFocus++
    }

    fun guardHostReplyComposer(): Boolean {
        if (shouldForwardReplyToHost(session.isActive, bindHostComposer)) return true
        if (session.isActive && !bindHostComposer) context.showToast("暂不支持在此弹层回复")
        return false
    }

    fun toggleLike(target: CommentItem) = session.toggleLike(target)
    fun toggleDislike(target: CommentItem) = session.toggleDislike(target)
    fun openReplySheet(target: CommentItem, focusRpid: Long = 0L) = session.openThread(target, focusRpid)
}

@Composable
internal fun rememberCommentPageRuntime(request: CommentScreenRequest, bindHostComposer: Boolean = true): CommentPageRuntime {
    val ui = remember { CommentPagePresentationStateHolder() }
    val page = LocalVideoPageState.current
    val parent = rememberCoroutineScope()
    val dependencies = page.dependencies.comments
    val owner = dependencies.session.identity
    val generation by dependencies.likeGeneration.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val latestPage by rememberUpdatedState(page)
    val latestRequest by rememberUpdatedState(request)
    val session = remember(owner, generation, page, request.bvid, request.commentOid, request.commentType) {
        dependencies.controllers.session(
            request = CommentSessionRequest(
                aid = latestRequest.aid,
                upMid = latestRequest.upMid,
                title = latestRequest.title,
                bvid = latestRequest.bvid,
                commentOid = latestRequest.commentOid,
                commentType = latestRequest.commentType,
            ),
            dependencies = CommentSessionDependencies(
                profile = { latestPage.dependencies.comments.session.value },
                recordSentHistory = { text, rpid, root ->
                    latestPage.dependencies.sentHistory.record(
                        "comment", text, latestRequest.bvid, latestRequest.title,
                        rpid = if (latestRequest.commentType == 1) rpid else 0L,
                        root = if (latestRequest.commentType == 1) root else 0L,
                    )
                },
            ),
            parentScope = parent,
        )
    }
    val scope = remember(session) {
        CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    }
    DisposableEffect(session) {
        onDispose { session.close(); scope.cancel() }
    }
    val menu = remember(session, context, scope, request.bvid, page, bindHostComposer) {
        CommentMenuStateHolder(context, scope, session, request.bvid) { target ->
            if (!shouldForwardReplyToHost(session.isActive, bindHostComposer)) {
                if (session.isActive && !bindHostComposer) context.showToast("暂不支持在此弹层回复")
                return@CommentMenuStateHolder
            }
            val root = if (target.root > 0) target.root else target.rpid
            page.replyTarget.set(target.uname, target.mid, root, target.rpid, target.message)
            page.requestReplyFocus++
        }
    }
    val listState = rememberLazyListState()
    return remember(request, session, ui, page, menu, listState, scope, context, bindHostComposer) {
        CommentPageRuntime(request, session, ui, page, menu, listState, scope, context, bindHostComposer)
    }
}
