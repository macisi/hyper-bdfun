package com.aritxonly.bdfun.infra.bili.message

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.common.normalizeHttpsUrl
import com.aritxonly.bdfun.core.domain.ChatPreferenceAction
import com.aritxonly.bdfun.core.domain.ChatUploadedImage
import com.aritxonly.bdfun.core.domain.SessionAction
import com.aritxonly.bdfun.core.domain.acknowledgeUnreadSessions
import com.aritxonly.bdfun.core.domain.sessionContinuation
import com.aritxonly.bdfun.core.model.message.*
import com.aritxonly.bdfun.infra.bili.BILI_API
import com.aritxonly.bdfun.infra.bili.BILI_VC
import com.aritxonly.bdfun.infra.bili.BiliException
import com.aritxonly.bdfun.infra.bili.biliOutcome
import com.aritxonly.bdfun.infra.bili.cancellableCatching
import com.aritxonly.bdfun.infra.bili.encodeChatImage
import com.aritxonly.bdfun.infra.bili.mapper.mapMessageSessions
import com.aritxonly.bdfun.infra.bili.mapper.mapPrivateMessagePage
import com.aritxonly.bdfun.infra.bili.sessionPinOperation
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.util.UUID

internal fun privateIdentity(mid: Long): JSONObject =
    JSONObject().put("private_id", JSONObject().put("talker_uid", mid))

/**
 * B 站私信统一深模块：
 * 单点收口 Web-VC 与 App-gRPC 双通道分流、置顶/免打扰去重、撤回能力与结构化 [BiliException] 归一化。
 */
internal class BiliImClient(
    private val transport: ImTransport,
    private val clock: () -> Long = System::currentTimeMillis,
    private val devIdGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun sessions(followingOnly: Boolean, sessionTs: Long = 0L, pageSize: Int = 25): MessageSessionPage {
        val creds = requireAuthenticated()
        val web = creds.mode == ImAuthMode.WebOnly
        val params = mutableMapOf(
            "session_type" to if (web) "1" else "4",
            "group_fold" to if (web) "1" else "0",
            "unfollow_fold" to "0",
            "sort_rule" to "2",
            "size" to pageSize.toString(),
            "mobi_app" to "web",
        )
        if (web) params["build"] = "0"
        if (sessionTs > 0L) params["session_ts"] = sessionTs.toString()
        val data = httpData(ImHttpCall("/session_svr/v1/session_svr/get_sessions", params, signed = web))
        val mapped = mapMessageSessions(data, followingOnly, pageSize)
        return MessageSessionPage(
            enrichSessionUsers(mapped.items),
            sessionContinuation(sessionTs, mapped.nextTimestamp, mapped.hasMore),
        )
    }

    suspend fun inbox(cursor: String?, pageType: Int = 1): MessageInboxPage {
        val creds = requireAuthenticated()
        if (creds.mode == ImAuthMode.WebOnly) {
            if (pageType != 1) throw BiliException(-101, WEB_UNSUPPORTED_INBOX_MESSAGE)
            val page = sessions(followingOnly = false, sessionTs = cursor?.toLongOrNull() ?: 0L)
            return MessageInboxPage(page.items, page.next?.toString())
        }
        val pagination = cursor?.let { raw ->
            try { JSONObject(raw) } catch (_: Exception) { throw BiliException(-400, "无效分页游标") }
        } ?: JSONObject()
        val request = JSONObject().put("pagination_params", pagination)
        val data = if (pageType == 1) {
            appGrpc("SessionMain", request)
        } else {
            appGrpc("SessionSecondary", request.put("page_type", pageType))
        }
        return mapImInbox(data, cursor)
    }

    suspend fun clearInbox(pageType: Int) {
        requireAppGrpc(WEB_UNSUPPORTED_INBOX_MESSAGE)
        appGrpc("DeleteSessionList", JSONObject().put("page_type", pageType))
    }

    suspend fun readInbox(pageType: Int, sessions: List<MessageSession>): Boolean {
        val creds = requireAuthenticated()
        if (creds.mode == ImAuthMode.WebOnly) return acknowledgeSessions(sessions)
        appGrpc("ClearUnread", JSONObject().put("page_type", pageType))
        return true
    }

    suspend fun mutateSession(session: MessageSession, action: SessionAction) {
        when (action) {
            SessionAction.Delete -> deleteSession(session.talkerId, session.sessionType)
            SessionAction.Pin -> setPinned(session.talkerId, !session.pinned, session.sessionType, session.preferences.identity)
            SessionAction.Mute -> setMuted(session.talkerId, !session.muted)
            SessionAction.Read -> { acknowledgeSessions(listOf(session)) }
        }
    }

    suspend fun history(session: MessageSession, before: Long? = null): ChatMessagePage {
        val creds = requireAuthenticated()
        if (creds.mode == ImAuthMode.WebOnly) {
            val params = mapOf(
                "talker_id" to session.talkerId.toString(),
                "session_type" to session.sessionType.toString(),
                "size" to "30",
                "sender_device_id" to "1",
                "build" to "0",
                "mobi_app" to "web",
                "web_location" to "333.1296",
            ) + (before?.let { mapOf("end_seqno" to it.toString(), "begin_seqno" to "0") } ?: emptyMap())
            val data = httpData(ImHttpCall("/svr_sync/v1/svr_sync/fetch_session_msgs", params, signed = true))
            return mapPrivateMessagePage(data, creds.mid, before)
        }
        val request = JSONObject()
            .put("talker_id", session.talkerId)
            .put("session_type", session.sessionType.takeIf { it > 0 } ?: 1)
            .put("size", 20)
            .put("dev_id", "1")
        if (before != null) request.put("end_seqno", before).put("begin_seqno", 0)
        val result = legacyGrpc("SyncFetchSessionMsgs", "ReqSessionMsg", "RspSessionMsg", request)
        if (!result.has("min_seqno")) {
            val minSeq = result.optJSONArray("messages").imObjects().minOfOrNull { it.optLong("msg_seqno") } ?: 0L
            result.put("min_seqno", minSeq)
        }
        return mapPrivateMessagePage(result, creds.mid, before)
    }

    suspend fun sendText(session: MessageSession, text: String): Boolean =
        if (text.isBlank()) false
        else sendRawMessage(session.talkerId, session.sessionType, MSG_TYPE_TEXT, JSONObject().put("content", text).toString())

    suspend fun sendImage(session: MessageSession, image: ChatUploadedImage): Boolean =
        sendRawMessage(session.talkerId, session.sessionType, MSG_TYPE_IMAGE, encodeChatImage(image))

    suspend fun shareToFriend(mid: Long, text: String, aid: Long, epId: Long): Boolean = when {
        epId > 0L || aid > 0L -> {
            val card = JSONObject().put("source", if (epId > 0L) 16 else 5).put("id", if (epId > 0L) epId else aid).toString()
            sendRawMessage(mid, 1, MSG_TYPE_SHARE_CARD, card)
        }
        text.isBlank() -> false
        else -> sendRawMessage(mid, 1, MSG_TYPE_TEXT, JSONObject().put("content", text).toString())
    }

    suspend fun withdraw(session: MessageSession, message: ChatMessage) {
        if (!message.isMine || message.withdrawn) throw BiliException(-400, "只能撤回自己的消息")
        sendRawMessage(session.talkerId, session.sessionType, MSG_TYPE_WITHDRAW, message.id.toString())
    }

    suspend fun uploadImage(reference: String): ChatUploadedImage =
        transport.uploadImage(reference, requireAuthenticated().csrf)

    suspend fun reportMessage(message: ChatMessage, reason: Int, description: String) {
        val creds = requireAuthenticated()
        val params = mapOf(
            "biz_code" to "4",
            "accused_uid" to message.senderId.toString(),
            "object_id" to message.senderId.toString(),
            "reason_type" to reason.toString(),
            "reason_desc" to description,
            "module" to "604",
            "comment" to JSONObject().put("group_id", 0).put("msg_key", message.id.toString()).toString(),
            "extra" to "{\"msg_keys\":[]}",
            "csrf" to creds.csrf,
        )
        transport.http(ImHttpCall("/x/bplus/im/report/add", params, base = BILI_VC, method = "POST"))
    }

    suspend fun acknowledge(session: MessageSession, sequence: Long) {
        acknowledgeSessions(listOf(session.copy(unread = 1, maxSeqno = sequence)))
    }

    suspend fun acknowledgeSessions(sessions: List<MessageSession>): Boolean {
        val creds = requireAuthenticated()
        try {
            acknowledgeUnreadSessions(sessions) { session ->
                val params = vcSessionParams(session.talkerId, session.sessionType, creds.csrf) +
                    ("ack_seqno" to session.maxSeqno.toString())
                transport.http(ImHttpCall("/session_svr/v1/session_svr/update_ack", params, signed = true))
            }
        } catch (e: IllegalStateException) {
            throw BiliException(-400, e.message ?: "会话缺少已读位置，请刷新后重试")
        }
        return true
    }

    suspend fun setPinned(talkerId: Long, pinned: Boolean, sessionType: Int = 1, identity: String = "") {
        val creds = requireAuthenticated()
        if (creds.mode == ImAuthMode.WebOnly) {
            val params = vcSessionParams(talkerId, sessionType, creds.csrf) + ("op_type" to sessionPinOperation(pinned))
            transport.http(ImHttpCall("/session_svr/v1/session_svr/set_top", params, method = "POST", signed = true))
            return
        }
        // B 站 IM gRPC 协议历史拼写差异：方法名为 UnpinSession（小写 p），protobuf 类型名为 UnPinSessionReq/Reply（大写 P）。
        val sessionId = identity.takeIf { it.isNotBlank() }?.let { raw ->
            try { JSONObject(raw) } catch (_: Exception) { privateIdentity(talkerId) }
        } ?: privateIdentity(talkerId)
        appGrpc(
            method = if (pinned) "PinSession" else "UnpinSession",
            payload = JSONObject().put("session_id", sessionId),
            typePrefix = if (pinned) "PinSession" else "UnPinSession",
        )
    }

    suspend fun setMuted(talkerId: Long, muted: Boolean) {
        val creds = requireAuthenticated()
        val params = mapOf(
            "uid" to creds.mid.toString(),
            "dnd_uid" to talkerId.toString(),
            "setting" to if (muted) "1" else "0",
            "csrf" to creds.csrf,
            "csrf_token" to creds.csrf,
            "mobi_app" to "web",
            "build" to "0",
        )
        transport.http(ImHttpCall("/link_setting/v1/link_setting/set_msg_dnd", params, method = "POST"))
    }

    suspend fun deleteSession(talkerId: Long, sessionType: Int = 1) {
        val creds = requireAuthenticated()
        transport.http(ImHttpCall("/session_svr/v1/session_svr/remove_session", vcSessionParams(talkerId, sessionType, creds.csrf), method = "POST", signed = true))
    }

    suspend fun chatPreferences(talker: Long): ChatPreferences {
        val creds = requireAuthenticated()
        val ss = imChatReadStage("聊天偏好") {
            httpData(ImHttpCall("/link_setting/v1/link_setting/get_session_ss", imChatReadParams(creds.csrf, mapOf("talker_uid" to talker.toString()))))
        }
        val dnd = imChatReadStage("免打扰设置") {
            httpData(ImHttpCall("/link_setting/v1/link_setting/get_msg_dnd", imChatReadParams(creds.csrf, mapOf("own_uid" to creds.mid.toString(), "uids_str" to talker.toString()))))
        }
        val pin = if (creds.mode == ImAuthMode.WebOnly) null else biliOutcome {
            imChatReadStage("置顶设置") {
                appGrpc("SessionUpdate", JSONObject().put("session_id", privateIdentity(talker)))
                    .optJSONObject("session")?.optBoolean("is_pinned") ?: throw BiliException(-1, "响应缺少会话")
            }
        }
        val user = imChatReadStage("聊天资料") {
            transport.http(ImHttpCall("/x/im/user_infos", imChatReadParams(creds.csrf, mapOf("uids" to talker.toString()))))
                .optJSONArray("data")?.optJSONObject(0)
        }
        return ChatPreferences(
            name = user?.optString("name").orEmpty(),
            avatar = normalizeHttpsUrl(user?.optString("face").orEmpty()),
            pinned = (pin as? Outcome.Success)?.value,
            muted = dnd.optJSONArray("uid_settings")?.optJSONObject(0)?.optInt("setting") == 1,
            push = if (ss.optInt("show_push_setting") == 1) ss.optInt("push_setting") == 0 else null,
            blocked = ss.optInt("follow_status") == 128,
            pinError = (pin as? Outcome.Failure)?.error?.messageOr("置顶设置加载失败"),
        )
    }

    suspend fun setChatPreference(talker: Long, action: ChatPreferenceAction, enabled: Boolean) {
        when (action) {
            ChatPreferenceAction.Pin -> setPinned(talkerId = talker, pinned = enabled)
            ChatPreferenceAction.Mute -> setMuted(talkerId = talker, muted = enabled)
            ChatPreferenceAction.Push -> {
                val params = imChatReadParams(requireAuthenticated().csrf, mapOf("setting" to if (enabled) "0" else "1", "talker_uid" to talker.toString()))
                transport.http(ImHttpCall("/link_setting/v1/link_setting/set_push_ss", params, method = "POST"))
            }
            ChatPreferenceAction.Block -> {
                val params = imChatReadParams(requireAuthenticated().csrf, mapOf("fid" to talker.toString(), "act" to if (enabled) "5" else "6", "re_src" to "11"))
                transport.http(ImHttpCall("/x/relation/modify", params, base = BILI_API, method = "POST"))
            }
        }
    }

    suspend fun settings(type: Int): ImSettingsPage {
        requireAppGrpc(WEB_UNSUPPORTED_SETTINGS_MESSAGE)
        return mapImSettings(appGrpc("GetImSettings", JSONObject().put("type", type)))
    }

    suspend fun setSetting(setting: ImSetting, enabled: Boolean?, choice: Int?) {
        requireAppGrpc(WEB_UNSUPPORTED_SETTINGS_MESSAGE)
        appGrpc("SetImSettings", settingUpdate(setting, enabled, choice))
    }

    suspend fun keywords(): MessageKeywordList {
        requireAppGrpc(WEB_UNSUPPORTED_SETTINGS_MESSAGE)
        val data = appGrpc("KeywordBlockingList")
        return MessageKeywordList(
            keywords = data.optJSONArray("items").imObjects().map { it.optString("keyword") },
            listLimit = data.optInt("list_limit"),
            charLimit = data.optInt("char_limit"),
            limitText = data.optString("list_limit_text"),
        )
    }

    suspend fun addKeyword(keyword: String) {
        requireAppGrpc(WEB_UNSUPPORTED_SETTINGS_MESSAGE)
        appGrpc("KeywordBlockingAdd", JSONObject().put("keyword", keyword))
    }

    suspend fun deleteKeyword(keyword: String) {
        requireAppGrpc(WEB_UNSUPPORTED_SETTINGS_MESSAGE)
        appGrpc("KeywordBlockingDelete", JSONObject().put("keyword", keyword))
    }

    private suspend fun sendRawMessage(talkerId: Long, sessionType: Int, msgType: Int, content: String): Boolean {
        val creds = requireAuthenticated()
        val nowSeconds = clock() / 1000L
        val devId = devIdGenerator()
        val receiverType = sessionType.takeIf { it > 0 } ?: 1
        if (creds.mode == ImAuthMode.WebOnly) {
            val csrf = creds.csrf.ifBlank { throw BiliException(-101, "请先登录") }
            val params = mapOf(
                "msg[sender_uid]" to creds.mid.toString(),
                "msg[receiver_id]" to talkerId.toString(),
                "msg[receiver_type]" to receiverType.toString(),
                "msg[msg_type]" to msgType.toString(),
                "msg[msg_status]" to "0",
                "msg[dev_id]" to devId,
                "msg[timestamp]" to nowSeconds.toString(),
                "msg[new_face_version]" to "1",
                "msg[content]" to content,
                "from_firework" to "0",
                "build" to "0",
                "mobi_app" to "web",
                "csrf" to csrf,
                "csrf_token" to csrf,
            )
            transport.http(ImHttpCall("/web_im/v1/web_im/send_msg", params, method = "POST"))
            return true
        }
        val msg = JSONObject()
            .put("sender_uid", creds.mid).put("receiver_type", receiverType).put("receiver_id", talkerId)
            .put("msg_type", msgType).put("content", content).put("timestamp", nowSeconds)
            .put("msg_status", 0).put("new_face_version", 1)
        legacyGrpc("SendMsg", "ReqSendMsg", "RspSendMsg", JSONObject().put("msg", msg).put("dev_id", devId))
        return true
    }

    private suspend fun enrichSessionUsers(items: List<MessageSession>): List<MessageSession> {
        val needResolve = items.filter { it.name.isBlank() && it.sessionType == 1 && !it.isSystem }
        if (needResolve.isEmpty()) return items
        return coroutineScope {
            val limit = Semaphore(8)
            val resolved = needResolve.map { session ->
                async {
                    limit.withPermit {
                        cancellableCatching { transport.resolveUserBrief(session.talkerId) }
                            .getOrNull()?.let { session.id to it }
                    }
                }
            }.awaitAll().filterNotNull().toMap()
            items.map { session -> resolved[session.id]?.let { (n, a) -> session.copy(name = n, avatar = a) } ?: session }
        }
    }

    private suspend fun appGrpc(method: String, payload: JSONObject = JSONObject(), typePrefix: String = method): JSONObject =
        transport.grpc(ImGrpcCall(ImGrpcService.AppIm, method, "${typePrefix}Req", "${typePrefix}Reply", payload))

    private suspend fun legacyGrpc(method: String, req: String, reply: String, payload: JSONObject): JSONObject =
        transport.grpc(ImGrpcCall(ImGrpcService.LegacyInterface, method, req, reply, payload))

    private suspend fun httpData(call: ImHttpCall): JSONObject =
        transport.http(call).optJSONObject("data") ?: JSONObject()

    private fun vcSessionParams(talkerId: Long, sessionType: Int, csrf: String): Map<String, String> = mapOf(
        "talker_id" to talkerId.toString(),
        "session_type" to (sessionType.takeIf { it > 0 } ?: 1).toString(),
        "csrf" to csrf,
        "csrf_token" to csrf,
        "mobi_app" to "web",
        "build" to "0",
    )

    private fun requireAuthenticated(): ImCredentials {
        val creds = transport.credentials()
        if (creds.mode == ImAuthMode.Unauthenticated) throw BiliException(-101, "请先登录")
        return creds
    }

    private fun requireAppGrpc(webUnsupportedMessage: String): ImCredentials = when (val creds = transport.credentials()) {
        else -> when (creds.mode) {
            ImAuthMode.AppGrpc -> creds
            ImAuthMode.WebOnly -> throw BiliException(-101, webUnsupportedMessage)
            ImAuthMode.Unauthenticated -> throw BiliException(-101, "请先登录")
        }
    }

    companion object {
        internal const val WEB_UNSUPPORTED_INBOX_MESSAGE = "网页登录暂不支持此消息操作，请重新扫码获取 App 凭证"
        internal const val WEB_UNSUPPORTED_SETTINGS_MESSAGE = "消息设置与屏蔽词需要 App 登录凭证，请重新扫码登录"
        private const val MSG_TYPE_TEXT = 1
        private const val MSG_TYPE_IMAGE = 2
        private const val MSG_TYPE_WITHDRAW = 5
        private const val MSG_TYPE_SHARE_CARD = 7
    }
}
