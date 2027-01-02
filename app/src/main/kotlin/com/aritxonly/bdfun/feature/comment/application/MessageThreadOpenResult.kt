package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.domain.CommentQuery

internal sealed interface MessageThreadOpenResult {
    data object Opened : MessageThreadOpenResult
    data object AlreadyOpen : MessageThreadOpenResult
    data object Inactive : MessageThreadOpenResult
    data object NotFound : MessageThreadOpenResult
    data object Failed : MessageThreadOpenResult
    data object Superseded : MessageThreadOpenResult
}

internal fun classifyMessageThreadOpen(
    expected: CommentQuery,
    loaded: CommentListState,
    active: Boolean,
    sheetVisible: Boolean,
): MessageThreadOpenResult = when {
    sheetVisible -> MessageThreadOpenResult.AlreadyOpen
    !active -> MessageThreadOpenResult.Inactive
    loaded.query != expected -> MessageThreadOpenResult.Superseded
    loaded.error != null -> MessageThreadOpenResult.Failed
    loaded.threadRoot != null -> MessageThreadOpenResult.Opened
    else -> MessageThreadOpenResult.NotFound
}

internal fun projectSessionState(
    main: CommentListState,
    replies: CommentListState,
    action: CommentActionState,
    meta: ThreadMetaState,
    repliesCollapsed: Boolean,
): CommentSessionState {
    val ordered = orderThreadReplies(replies.items, replies.query.sortHot)
    val merged = mergeThreadReplies(ordered, meta.extra, meta.deleted)
    val thread = CommentThreadSessionState(
        visible = meta.visible,
        target = meta.target,
        focusRpid = meta.focusRpid,
        replies = merged,
        localCount = meta.extra.size,
        loading = replies.loading || replies.loadingMore,
        end = replies.end || (meta.focusRpid > 0L && replies.error != null),
        error = replies.error,
        sortHot = replies.query.sortHot,
        page = replies.page,
        latestLocalRpid = meta.latestLocalRpid,
        localRevision = meta.localRevision,
    )
    return CommentSessionState(
        main = main,
        thread = thread,
        action = action,
        repliesCollapsed = repliesCollapsed,
    )
}
