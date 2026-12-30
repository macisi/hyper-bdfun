package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.MessageSessionsRepository
import com.aritxonly.bdfun.core.domain.SessionAction
import com.aritxonly.bdfun.core.model.message.MessageSession
import com.aritxonly.bdfun.infra.bili.message.BiliImClient

internal class BiliMessageSessionsRepository(
    private val api: BiliApiContext,
    private val im: BiliImClient = api.imClient,
) : MessageSessionsRepository {
    override suspend fun sessions(cursor: Long, onEnriched: (List<MessageSession>) -> Unit) =
        biliOutcome(BiliErrorPolicy.Structured) { im.sessions(followingOnly = false, sessionTs = cursor) }

    override suspend fun inbox(cursor: String?, pageType: Int, onEnriched: (List<MessageSession>) -> Unit) =
        biliOutcome(BiliErrorPolicy.Structured) { im.inbox(cursor, pageType) }

    override suspend fun clearInbox(pageType: Int) =
        biliOutcome(BiliErrorPolicy.Structured) { im.clearInbox(pageType) }

    override suspend fun readInbox(pageType: Int, sessions: List<MessageSession>) =
        biliOutcome(BiliErrorPolicy.Structured) { im.readInbox(pageType, sessions) }

    /** 与首页消息红点同源：gRPC 的 GetTotalUnread 不返回 reply/at，导致「回复与@」没有角标。 */
    override suspend fun unread() =
        biliOutcome(BiliErrorPolicy.Structured) { api.messageFeedUnread() }

    override suspend fun clearUnread(sessions: List<MessageSession>) =
        biliOutcome(BiliErrorPolicy.Structured) { api.clearAllUnread(sessions) }

    override suspend fun mutate(session: MessageSession, action: SessionAction) =
        biliOutcome(BiliErrorPolicy.Structured) { im.mutateSession(session, action) }
}
