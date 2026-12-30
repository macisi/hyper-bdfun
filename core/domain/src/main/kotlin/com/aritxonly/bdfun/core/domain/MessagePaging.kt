package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.message.MessageCursor
import com.aritxonly.bdfun.core.model.message.MessageSession

/** A filtered/empty visible page must still advance by the server cursor. */
fun messageContinuation(previous: MessageCursor?, id: Long, time: Long, ended: Boolean): MessageCursor? =
    MessageCursor(id, time).takeIf { !ended && id > 0L && it != previous }

fun sessionContinuation(previous: Long, next: Long, hasMore: Boolean): Long? =
    next.takeIf { hasMore && it > 0L && (previous == 0L || it < previous) }

/** Complete every acknowledgement or propagate the failure; never turn partial success into true. */
suspend fun acknowledgeUnreadSessions(sessions: List<MessageSession>, ack: suspend (MessageSession) -> Unit) {
    for (session in sessions.groupBy { it.id }.values.map { group -> group.maxBy { it.maxSeqno } }.filter { it.unread > 0 || it.preferences.unreadDot }) {
        check(session.maxSeqno > 0L) { "会话缺少已读位置，请刷新后重试" }
        ack(session)
    }
}
