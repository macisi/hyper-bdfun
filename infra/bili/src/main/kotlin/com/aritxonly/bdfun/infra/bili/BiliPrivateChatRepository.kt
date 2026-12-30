package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.ChatUploadedImage
import com.aritxonly.bdfun.core.domain.PrivateChatRepository
import com.aritxonly.bdfun.core.model.message.ChatMessage
import com.aritxonly.bdfun.core.model.message.MessageSession
import com.aritxonly.bdfun.infra.bili.message.BiliImClient

internal class BiliPrivateChatRepository(
    private val api: BiliApiContext,
    private val im: BiliImClient = api.imClient,
) : PrivateChatRepository {
    override suspend fun withdraw(session: MessageSession, message: ChatMessage) =
        biliOutcome(BiliErrorPolicy.Structured, "撤回失败") {
            im.withdraw(session, message)
        }

    override suspend fun report(message: ChatMessage, reason: Int, description: String) =
        biliOutcome(BiliErrorPolicy.Structured, "举报失败") {
            im.reportMessage(message, reason, description)
        }

    override suspend fun page(session: MessageSession, before: Long?) =
        biliOutcome(BiliErrorPolicy.Structured, "历史消息加载失败") {
            im.history(session, before)
        }

    override suspend fun acknowledge(session: MessageSession, sequence: Long) =
        biliOutcome(BiliErrorPolicy.Structured, "标记已读失败") {
            im.acknowledge(session, sequence)
        }

    override suspend fun myAvatar() =
        biliOutcome(BiliErrorPolicy.Structured) { api.nav()?.face.orEmpty() }

    override suspend fun uploadImage(reference: String) =
        biliOutcome(BiliErrorPolicy.Structured, "发送失败，请稍后重试") {
            im.uploadImage(reference)
        }

    override suspend fun sendImage(session: MessageSession, image: ChatUploadedImage) =
        biliOutcome(BiliErrorPolicy.Structured, "发送失败，请稍后重试") {
            im.sendImage(session, image)
        }

    override suspend fun shareToFriend(mid: Long, text: String, aid: Long, epId: Long) =
        biliOutcome(BiliErrorPolicy.Structured, "分享失败") {
            im.shareToFriend(mid, text, aid, epId)
        }

    override suspend fun sendText(session: MessageSession, text: String) =
        biliOutcome(BiliErrorPolicy.Structured, "发送失败，请稍后重试") {
            im.sendText(session, text)
        }
}
