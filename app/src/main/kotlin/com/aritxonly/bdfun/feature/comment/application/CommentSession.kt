package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.comment.CommentMention
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal data class ThreadMetaState(
    val visible: Boolean = false,
    val target: CommentItem? = null,
    val focusRpid: Long = 0L,
    val extra: List<CommentItem> = emptyList(),
    val deleted: Set<Long> = emptySet(),
    val latestLocalRpid: Long = 0L,
    val localRevision: Long = 0L,
)

/**
 * 评论统一会话模块：收口主列表、楼中楼列表/本地投影、单一互动/发送/删除执行器与消息定位，
 * 让评论页与楼中楼面板共享同一账号代次与生命周期。
 */
internal class CommentSession(
    val request: CommentSessionRequest,
    private val deps: CommentSessionDependencies,
    private val listHolder: CommentListStateHolder,
    private val repliesHolder: CommentListStateHolder,
    private val actionsHolder: CommentActionsStateHolder,
    parentScope: CoroutineScope,
    private val pictureUrls: (String?) -> List<String> = { emptyList() },
) {
    private val sessionScope = CoroutineScope(
        parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]),
    )
    private val mutableEffects = MutableSharedFlow<CommentSessionEffect>(extraBufferCapacity = 32)
    private val mutableThreadMeta = MutableStateFlow(ThreadMetaState())
    private val mutableRepliesCollapsed = MutableStateFlow(false)
    private var started = false
    private var closed = false
    private var consumedFocusKey = ""
    private var observerJob: Job? = null

    private val mutableState = MutableStateFlow(
        projectSessionState(
            main = listHolder.state.value,
            replies = repliesHolder.state.value,
            action = actionsHolder.state.value,
            meta = mutableThreadMeta.value,
            repliesCollapsed = false,
        ),
    )

    val state: StateFlow<CommentSessionState> = mutableState.asStateFlow()
    val effects: SharedFlow<CommentSessionEffect> = mutableEffects.asSharedFlow()
    val isActive: Boolean get() = !closed && actionsHolder.isActive

    init {
        startProjection()
    }

    fun start() {
        if (closed || started) return
        started = true
        mutableThreadMeta.update { it.copy(extra = emptyList()) }
        sessionScope.launch { listHolder.reset(request.query()) }
    }

    suspend fun refresh() {
        if (closed) return
        mutableThreadMeta.update { it.copy(extra = emptyList()) }
        listHolder.reload()
    }

    fun toggleMainSort() {
        if (closed) return
        val next = listHolder.state.value.query.let { it.copy(sortHot = !it.sortHot) }
        mutableThreadMeta.update { it.copy(extra = emptyList()) }
        sessionScope.launch { listHolder.reset(next) }
    }

    fun shouldLoadMoreMain(last: Int, count: Int): Boolean =
        !closed && listHolder.shouldLoadMore(last, count)

    suspend fun loadMoreMain() {
        if (!closed) listHolder.loadMore()
    }

    fun toggleAllRepliesCollapsed() {
        if (!closed) mutableRepliesCollapsed.update { !it }
    }

    fun onFullscreenChanged(fullscreen: Boolean) {
        if (closed || !fullscreen) return
        dismissThread()
        mutableEffects.tryEmit(CommentSessionEffect.DismissMenu)
    }

    fun openThread(target: CommentItem, focusRpid: Long = 0L) {
        if (!isActive) return
        applyOpenThreadMeta(target, focusRpid)
        sessionScope.launch { repliesHolder.reset(request.query(target.rpid, sortHot = false)) }
    }

    fun toggleThreadSort() {
        if (!isActive) return
        val target = mutableThreadMeta.value.target ?: return
        val sortHot = !repliesHolder.state.value.query.sortHot
        mutableThreadMeta.update { it.copy(extra = emptyList()) }
        sessionScope.launch { repliesHolder.reset(request.query(target.rpid, sortHot)) }
    }

    fun loadMoreThread() {
        if (!isActive) return
        val target = mutableThreadMeta.value.target ?: return
        val replies = repliesHolder.state.value
        val next = replies.page + 1
        sessionScope.launch {
            if (next <= 1) repliesHolder.reset(request.query(target.rpid, replies.query.sortHot))
            else repliesHolder.loadMore()
        }
    }

    /** 仅收起可见态与焦点，保留 target 让关闭弹簧动画完整退场。 */
    fun dismissThread() {
        mutableThreadMeta.update { it.copy(visible = false, focusRpid = 0L) }
    }

    fun toggleLike(item: CommentItem) {
        if (!isActive) return
        sessionScope.launch {
            actionsHolder.toggleLike(item)?.let(::emitToast)
        }
    }

    fun toggleDislike(item: CommentItem) {
        if (!isActive) return
        sessionScope.launch {
            actionsHolder.toggleDislike(item)?.let(::emitToast)
        }
    }

    fun report(item: CommentItem) {
        if (!isActive) return
        sessionScope.launch {
            val ok = actionsHolder.report(item.rpid)
            currentCoroutineContext().ensureActive()
            if (!isActive) return@launch
            emitToast(if (ok) "已举报" else "举报失败")
        }
    }

    fun block(item: CommentItem) {
        if (!isActive) return
        sessionScope.launch {
            val ok = actionsHolder.block(item.mid)
            currentCoroutineContext().ensureActive()
            if (!isActive) return@launch
            emitToast(if (ok) "已加入黑名单" else "操作失败")
        }
    }

    fun delete(item: CommentItem) {
        if (!isActive) return
        sessionScope.launch {
            val ok = actionsHolder.delete(item.rpid)
            currentCoroutineContext().ensureActive()
            if (!isActive) return@launch
            if (!ok) {
                emitToast("删除失败")
                return@launch
            }
            applyDeletedProjection(item)
            mutableEffects.tryEmit(CommentSessionEffect.BurstParticle(item.rpid))
            emitToast("已删除")
        }
    }

    suspend fun submitReply(input: CommentSubmitRequest): Boolean {
        if (!isActive) return false
        val visibleRoot = mutableThreadMeta.value.let { if (it.visible) it.target?.rpid ?: 0L else 0L }
        val (root, parent) = commentPostTarget(input.targetRoot, input.targetParent, visibleRoot)
        val message = threadReplyMessage(input.text, input.targetName, parent, root)
        val replyMention = if (parent > 0L && parent != root && input.targetMid > 0L && !input.targetName.isNullOrBlank()) {
            mapOf(input.targetName to input.targetMid)
        } else {
            emptyMap()
        }
        val atNameToMid = input.selectedMentions.filterKeys { "@$it" in input.text } + replyMention
        val result = actionsHolder.post(message, root, parent, input.pictures, atNameToMid, input.syncToDynamic)
            ?: return false
        currentCoroutineContext().ensureActive()
        if (!isActive) return false
        deps.recordSentHistory(input.text, result, root)
        val mentions = atNameToMid.map { (name, mid) -> CommentMention(mid, name) }
        val local = localCommentItem(
            rpid = result,
            text = message,
            profile = deps.profile(),
            oid = request.oidLong,
            root = root,
            parent = parent,
            nowMs = deps.clock(),
            mentions = mentions,
            pictures = pictureUrls(input.pictures),
        )
        applySubmittedProjection(root, local)
        emitToast("回复成功")
        return true
    }

    suspend fun focusComment(rootRpid: Long, targetRpid: Long) {
        if (rootRpid <= 0L || !isActive) return
        val key = "$rootRpid:$targetRpid"
        if (consumedFocusKey == key) return
        val nested = targetRpid > 0L && targetRpid != rootRpid
        if (nested) {
            when (openMessageThread(rootRpid, targetRpid)) {
                MessageThreadOpenResult.Opened -> { consumedFocusKey = key; return }
                MessageThreadOpenResult.AlreadyOpen,
                MessageThreadOpenResult.Inactive,
                MessageThreadOpenResult.Superseded -> return
                MessageThreadOpenResult.NotFound,
                MessageThreadOpenResult.Failed -> Unit
            }
        }
        while (currentCoroutineContext().isActive && isActive && !mutableThreadMeta.value.visible) {
            val current = listHolder.state.first { !it.loading && !it.loadingMore }
            if (mutableThreadMeta.value.visible || !isActive) return
            val index = current.items.indexOfFirst { it.rpid == rootRpid }
            if (index >= 0) {
                if (nested) openThread(current.items[index], targetRpid)
                consumedFocusKey = key
                if (!nested) mutableEffects.tryEmit(CommentSessionEffect.ScrollMainToIndexAndFlash(index, rootRpid))
                return
            }
            if (current.end || current.error != null || current.page !in 1..4) {
                if (resolveFallbackFocus(rootRpid, targetRpid, key)) return
                continue
            }
            listHolder.loadMore()
        }
    }

    private suspend fun resolveFallbackFocus(rootRpid: Long, targetRpid: Long, key: String): Boolean =
        when (openMessageThread(rootRpid, targetRpid)) {
            MessageThreadOpenResult.Opened -> { consumedFocusKey = key; true }
            MessageThreadOpenResult.NotFound -> {
                consumedFocusKey = key
                emitToast("未找到该评论，可能已被删除、折叠或屏蔽")
                true
            }
            MessageThreadOpenResult.Failed -> {
                emitToast("评论加载失败，请稍后重试")
                listHolder.state.first { it.loading }
                listHolder.state.first { !it.loading && !it.loadingMore }
                false
            }
            MessageThreadOpenResult.AlreadyOpen,
            MessageThreadOpenResult.Inactive,
            MessageThreadOpenResult.Superseded -> true
        }

    fun close() {
        if (closed) return
        closed = true
        started = false
        observerJob?.cancel()
        listHolder.close()
        repliesHolder.close()
        actionsHolder.close()
        sessionScope.cancel()
    }

    private suspend fun openMessageThread(root: Long, focus: Long): MessageThreadOpenResult {
        if (mutableThreadMeta.value.visible) return MessageThreadOpenResult.AlreadyOpen
        if (!isActive) return MessageThreadOpenResult.Inactive
        val query = request.query(root, sortHot = false)
        repliesHolder.reset(query)
        val loaded = repliesHolder.state.value
        val result = classifyMessageThreadOpen(query, loaded, isActive, mutableThreadMeta.value.visible)
        if (result == MessageThreadOpenResult.Opened) {
            applyOpenThreadMeta(requireNotNull(loaded.threadRoot), focus)
        }
        return result
    }

    private fun applyOpenThreadMeta(target: CommentItem, focusRpid: Long) {
        mutableThreadMeta.update { meta ->
            meta.copy(
                visible = true,
                target = target,
                focusRpid = focusRpid,
                extra = emptyList(),
                deleted = if (meta.target?.rpid == target.rpid) meta.deleted else emptySet(),
                latestLocalRpid = 0L,
                localRevision = 0L,
            )
        }
    }

    private fun applyDeletedProjection(item: CommentItem) {
        if (item.root > 0L) {
            listHolder.removePreviewReply(item.root, item.rpid)
            if (mutableThreadMeta.value.target?.rpid == item.root) {
                repliesHolder.remove(item.rpid)
                mutableThreadMeta.update { meta ->
                    if (meta.target?.rpid != item.root) meta
                    else meta.copy(extra = meta.extra.filterNot { it.rpid == item.rpid }, deleted = meta.deleted + item.rpid)
                }
            }
        } else {
            listHolder.remove(item.rpid)
            if (mutableThreadMeta.value.target?.rpid == item.rpid) dismissThread()
        }
    }

    private fun applySubmittedProjection(root: Long, local: CommentItem) {
        if (root <= 0L) {
            listHolder.prependLocal(local)
            mutableEffects.tryEmit(CommentSessionEffect.ScrollMainToHeaderAndFlash(local.rpid))
            return
        }
        val attached = listHolder.addLocalPreviewReply(root, local)
        val meta = mutableThreadMeta.value
        if (meta.visible && meta.target?.rpid == root && isActive) {
            mutableThreadMeta.update { current ->
                if (!current.visible || current.target?.rpid != root || local.root != root) current
                else current.copy(
                    extra = current.extra.filterNot { it.rpid == local.rpid } + local,
                    latestLocalRpid = local.rpid,
                    localRevision = current.localRevision + 1,
                )
            }
        } else if (attached) {
            mutableEffects.tryEmit(CommentSessionEffect.FlashMain(local.rpid))
        }
    }

    private fun startProjection() {
        observerJob?.cancel()
        observerJob = sessionScope.launch {
            combine(
                listHolder.state,
                repliesHolder.state,
                actionsHolder.state,
                mutableThreadMeta,
                mutableRepliesCollapsed,
            ) { main, replies, action, meta, collapsed ->
                projectSessionState(main, replies, action, meta, collapsed)
            }.collect { projected ->
                mutableState.value = projected
            }
        }
    }

    private fun emitToast(message: String) {
        mutableEffects.tryEmit(CommentSessionEffect.ShowToast(message))
    }
}
