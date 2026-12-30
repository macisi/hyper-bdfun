package com.aritxonly.bdfun.feature.message.application

import com.aritxonly.bdfun.core.application.SessionIdentity
import com.aritxonly.bdfun.core.domain.MessageBadgeRepository
import com.aritxonly.bdfun.core.domain.MessageFeedRepository
import com.aritxonly.bdfun.core.domain.MessageManagementRepository
import com.aritxonly.bdfun.core.domain.MessageSessionsRepository
import com.aritxonly.bdfun.core.domain.PrivateChatRepository
import com.aritxonly.bdfun.core.model.message.MessageSession

/**
 * 统一托管消息子系统的账号级装配、私聊草稿缓存与已读回执总线，
 * 在切号或退出登录时通过 [reset] 一并清理，避免进程级全局状态残留。
 */
internal class MessageStateFactory(
    private val privateChat: PrivateChatRepository,
    private val sessions: MessageSessionsRepository,
    private val management: MessageManagementRepository,
    private val badge: MessageBadgeRepository,
    private val feed: MessageFeedRepository,
    private val currentIdentity: () -> SessionIdentity,
    private val isClosed: () -> Boolean = { false },
) {
    val readReceipts = MessageReadReceiptBus()
    private val privateChatDrafts = mutableMapOf<Triple<Long?, Long, Int>, String>()

    fun reset() {
        privateChatDrafts.clear()
        readReceipts.reset()
    }

    fun privateChat(session: MessageSession): PrivateChatStateHolder {
        val identity = currentIdentity()
        val key = Triple(identity.mid, session.talkerId, session.sessionType)
        return PrivateChatStateHolder(
            repository = privateChat,
            session = session,
            isCurrentOwner = ownerGuard(identity),
            initialDraft = privateChatDrafts[key].orEmpty(),
            onDraftSaved = { draft ->
                if (draft.isEmpty()) privateChatDrafts.remove(key) else privateChatDrafts[key] = draft
            },
            onSessionRead = readReceipts::markRead,
        )
    }

    fun sessions(pageType: Int = 1): MessageSessionsStateHolder {
        val identity = currentIdentity()
        return MessageSessionsStateHolder(
            repository = sessions,
            isCurrentOwner = ownerGuard(identity),
            pageType = pageType,
            readReceipts = readReceipts,
        )
    }

    fun tools(tool: MessageTool): MessageToolsStateHolder {
        val identity = currentIdentity()
        return MessageToolsStateHolder(
            repository = management,
            tool = tool,
            isCurrentOwner = ownerGuard(identity),
            loadDynamic = { id, albumId ->
                if (id != null) feed.dynamic(id) else feed.dynamicByAlbum(checkNotNull(albumId))
            },
        )
    }

    fun badge(owner: Long?): MessageBadgeStateHolder = MessageBadgeStateHolder(badge, owner)

    fun feed(kind: MessageFeedKind): MessageFeedStateHolder {
        val identity = currentIdentity()
        return MessageFeedStateHolder(
            repository = feed,
            kind = kind,
            isCurrentOwner = ownerGuard(identity),
        )
    }

    private fun ownerGuard(identity: SessionIdentity): () -> Boolean =
        { !isClosed() && currentIdentity() == identity }
}
