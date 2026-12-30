package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.comment.CommentItem

internal fun threadListKeys(replies: List<CommentItem>): List<Any> =
    listOf("thread-op", "thread-head") + replies.map { it.rpid }

/** 回复根楼要定位到末尾；回复楼内评论保留用户当前视口。 */
internal fun shouldScrollToLocalThreadReply(reply: CommentItem, root: Long): Boolean =
    reply.parent == 0L || reply.parent == root
