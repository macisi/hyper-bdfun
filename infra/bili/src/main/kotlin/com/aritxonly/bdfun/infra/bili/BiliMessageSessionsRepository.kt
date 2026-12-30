package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.infra.bili.message.*
import org.json.JSONObject
import com.aritxonly.bdfun.core.model.message.*

internal class BiliMessageSessionsRepository(private val api: BiliApiContext) : MessageSessionsRepository {
    override suspend fun sessions(cursor: Long, onEnriched: (List<MessageSession>) -> Unit) =
        biliOutcome { api.messageSessions(false, cursor, onEnriched = onEnriched) }
    override suspend fun inbox(cursor: String?, pageType: Int, onEnriched: (List<MessageSession>) -> Unit) = biliOutcome {
        if (pageType == 1 && api.webOnlyIm) {
            val page = api.messageSessions(false, cursor?.toLongOrNull() ?: 0L, onEnriched = onEnriched)
            return@biliOutcome MessageInboxPage(page.items, page.next?.toString())
        }
        if (pageType != 1 && api.webOnlyIm) {
            throw BiliException(-101, "网页登录暂不支持此消息操作，请重新扫码获取 App 凭证")
        }
        val request = JSONObject().put("pagination_params", cursor?.let(::JSONObject) ?: JSONObject())
        val data = if (pageType == 1) api.imRequest("SessionMain", "SessionMainReq", "SessionMainReply", request)
            else api.imRequest("SessionSecondary", "SessionSecondaryReq", "SessionSecondaryReply", request.put("page_type", pageType))
        mapImInbox(data, cursor)
    }
    override suspend fun clearInbox(pageType: Int) = biliOutcome {
        if (api.webOnlyIm) {
            throw BiliException(-101, "网页登录暂不支持此消息操作，请重新扫码获取 App 凭证")
        }
        api.imRequest("DeleteSessionList", "DeleteSessionListReq", "DeleteSessionListReply", JSONObject().put("page_type", pageType)); Unit
    }
    override suspend fun readInbox(pageType: Int, sessions: List<MessageSession>) = biliOutcome {
        if (api.webOnlyIm) {
            api.markSessionsRead(sessions)
            return@biliOutcome true
        }
        api.imRequest("ClearUnread", "ClearUnreadReq", "ClearUnreadReply", JSONObject().put("page_type", pageType)); true
    }
    /** 与首页消息红点同源：gRPC 的 GetTotalUnread 不返回 reply/at，导致「回复与@」没有角标。 */
    override suspend fun unread() = biliOutcome { api.messageFeedUnread() }
    override suspend fun clearUnread(sessions: List<MessageSession>) = biliOutcome { api.clearAllUnread(sessions) }
    override suspend fun mutate(session: MessageSession, action: SessionAction) = biliOutcome {
        when (action) {
            SessionAction.Delete -> api.removeMessageSession(session)
            SessionAction.Pin -> {
                if (api.webOnlyIm) {
                    api.pinMessageSession(session, !session.pinned)
                } else {
                    val method = if (session.pinned) "UnpinSession" else "PinSession"
                    val type = if (session.pinned) "UnPinSession" else "PinSession"
                    val identity = session.preferences.identity.ifBlank {
                        JSONObject().put("private_id", JSONObject().put("talker_uid", session.talkerId)).toString()
                    }
                    api.imRequest(method, type + "Req", type + "Reply", JSONObject().put("session_id", JSONObject(identity)))
                }
            }
            SessionAction.Mute -> api.muteMessageSession(session, !session.muted)
            SessionAction.Read -> api.markSessionsRead(listOf(session))
        }
        Unit
    }
}
