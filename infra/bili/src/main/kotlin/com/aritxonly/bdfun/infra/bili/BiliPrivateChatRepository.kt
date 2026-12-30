package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.ChatUploadedImage
import com.aritxonly.bdfun.core.domain.PrivateChatRepository
import com.aritxonly.bdfun.core.model.message.ChatMessage
import com.aritxonly.bdfun.core.model.message.MessageSession
import com.aritxonly.bdfun.infra.bili.mapper.mapPrivateMessagePage
import com.aritxonly.bdfun.infra.bili.message.*
import org.json.JSONObject

internal class BiliPrivateChatRepository(private val api: BiliApiContext) : PrivateChatRepository {
    override suspend fun withdraw(session: MessageSession, message: ChatMessage) =
        biliOutcome(BiliErrorPolicy.RawMessage, "撤回失败") {
            check(message.isMine && !message.withdrawn) { "只能撤回自己的消息" }
            api.imSend(session.talkerId, message.id.toString(), 5); Unit
        }
    override suspend fun report(message: ChatMessage, reason: Int, description: String) =
        biliOutcome(BiliErrorPolicy.RawMessage, "举报失败") {
            api.dataRequest("/x/bplus/im/report/add", mapOf("biz_code" to "4", "accused_uid" to message.senderId.toString(),
                "object_id" to message.senderId.toString(), "reason_type" to reason.toString(), "reason_desc" to description,
                "module" to "604", "comment" to JSONObject().put("group_id", 0).put("msg_key", message.id.toString()).toString(),
                "extra" to "{\"msg_keys\":[]}", "csrf" to api.csrf), base = BILI_VC, method = "POST"); Unit
        }
    override suspend fun page(session: MessageSession, before: Long?) =
        biliOutcome(BiliErrorPolicy.RawMessage, "历史消息加载失败") {
            if (api.webOnlyIm) api.privateMessagePage(session.talkerId, session.sessionType, before = before)
            else mapPrivateMessagePage(api.imHistory(session.talkerId, before), api.mid, before)
        }
    override suspend fun acknowledge(session: MessageSession, sequence: Long) =
        biliOutcome(BiliErrorPolicy.RawMessage, "标记已读失败") {
            api.markSessionsRead(listOf(session.copy(unread = 1, maxSeqno = sequence))); Unit
        }
    override suspend fun myAvatar() = biliOutcome(BiliErrorPolicy.RawMessage, "") { api.nav()?.face.orEmpty() }
    override suspend fun uploadImage(reference: String) =
        biliOutcome(BiliErrorPolicy.RawMessage, "发送失败，请稍后重试") {
            api.imUploadImage(reference)
        }
    override suspend fun sendImage(session: MessageSession, image: ChatUploadedImage) =
        biliOutcome(BiliErrorPolicy.RawMessage, "发送失败，请稍后重试") {
            val content = encodeChatImage(image)
            if (api.webOnlyIm) api.sendPrivateMessage(session.talkerId, "", session.sessionType, content)
            else api.imSend(session.talkerId, content, 2)
        }
    override suspend fun shareToFriend(mid: Long, text: String, aid: Long, epId: Long) =
        biliOutcome(BiliErrorPolicy.RawMessage, "分享失败") {
            val web = api.webOnlyIm
            if (epId > 0 || aid > 0) {
                val card = JSONObject().put("source", if (epId > 0) 16 else 5)
                    .put("id", if (epId > 0) epId else aid).toString()
                if (web) api.sendPrivateMessage(mid, "", shareContent = card)
                else api.imSend(mid, card, 7)
            } else if (web) api.sendPrivateMessage(mid, text)
            else api.imSend(mid, JSONObject().put("content", text).toString())
        }

    override suspend fun sendText(session: MessageSession, text: String) =
        biliOutcome(BiliErrorPolicy.RawMessage, "发送失败，请稍后重试") {
            if (api.webOnlyIm) api.sendPrivateMessage(session.talkerId, text, session.sessionType)
            else api.imSend(session.talkerId, JSONObject().put("content", text).toString())
        }
}
