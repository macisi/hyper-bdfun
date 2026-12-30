package com.aritxonly.bdfun.feature.message.application

import com.aritxonly.bdfun.core.application.SessionIdentity
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.ChatPreferenceAction
import com.aritxonly.bdfun.core.domain.ChatUploadedImage
import com.aritxonly.bdfun.core.domain.MessageBadgeRepository
import com.aritxonly.bdfun.core.domain.MessageFeedRepository
import com.aritxonly.bdfun.core.domain.MessageManagementRepository
import com.aritxonly.bdfun.core.domain.MessageSessionsRepository
import com.aritxonly.bdfun.core.domain.PrivateChatRepository
import com.aritxonly.bdfun.core.domain.SessionAction
import com.aritxonly.bdfun.core.model.feed.FeedCounts
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor
import com.aritxonly.bdfun.core.model.message.ChatMessage
import com.aritxonly.bdfun.core.model.message.ChatMessagePage
import com.aritxonly.bdfun.core.model.message.ChatPreferences
import com.aritxonly.bdfun.core.model.message.ImSetting
import com.aritxonly.bdfun.core.model.message.ImSettingsPage
import com.aritxonly.bdfun.core.model.message.MessageContactsPage
import com.aritxonly.bdfun.core.model.message.MessageCursor
import com.aritxonly.bdfun.core.model.message.MessageFeedPage
import com.aritxonly.bdfun.core.model.message.MessageItem
import com.aritxonly.bdfun.core.model.message.MessageKeywordList
import com.aritxonly.bdfun.core.model.message.MessageLikeDetail
import com.aritxonly.bdfun.core.model.message.MessageNavigation
import com.aritxonly.bdfun.core.model.message.MessageSession
import com.aritxonly.bdfun.core.model.message.MessageSessionPage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageStateFactoryTest {
    private val chatSession = MessageSession("1_2", 2L, 1, "对方", "", "", 0L, 4, false)

    private fun factoryEnv(
        identityProvider: () -> SessionIdentity = { SessionIdentity(100L, 1L) },
        dynamicItem: FeedItem? = null,
    ): MessageStateFactory {
        val privateChatRepo = object : PrivateChatRepository {
            override suspend fun page(session: MessageSession, before: Long?) =
                Outcome.Success(ChatMessagePage(listOf(ChatMessage(1L, 2L, 1, "hi", sequence = 50L)), null))
            override suspend fun acknowledge(session: MessageSession, sequence: Long) = Outcome.Success(Unit)
            override suspend fun myAvatar() = Outcome.Success("")
            override suspend fun uploadImage(reference: String) = Outcome.Success(ChatUploadedImage("", 1, 1, 0.0))
            override suspend fun sendImage(session: MessageSession, image: ChatUploadedImage) = Outcome.Success(true)
            override suspend fun sendText(session: MessageSession, text: String) = Outcome.Success(true)
        }
        val sessionsRepo = object : MessageSessionsRepository {
            override suspend fun sessions(cursor: Long, onEnriched: (List<MessageSession>) -> Unit) =
                Outcome.Success(MessageSessionPage(listOf(chatSession), null))
            override suspend fun unread() = Outcome.Success(emptyMap<String, Int>())
            override suspend fun clearUnread(sessions: List<MessageSession>) = Outcome.Success(true)
            override suspend fun mutate(session: MessageSession, action: SessionAction) = Outcome.Success(Unit)
        }
        val managementRepo = object : MessageManagementRepository {
            override suspend fun likes(id: String, page: Int, lastMid: Long) = Outcome.Success(MessageLikeDetail("", emptyList()))
            override suspend fun settings(type: Int) = Outcome.Success(ImSettingsPage("", emptyList()))
            override suspend fun setSetting(setting: ImSetting, enabled: Boolean?, choice: Int?) = Outcome.Success(Unit)
            override suspend fun keywords() = Outcome.Success(MessageKeywordList(emptyList(), 0, 0, ""))
            override suspend fun addKeyword(keyword: String) = Outcome.Success(Unit)
            override suspend fun deleteKeyword(keyword: String) = Outcome.Success(Unit)
            override suspend fun contacts(group: Int, query: String, page: Int) = Outcome.Success(MessageContactsPage(emptyList(), false))
            override suspend fun chatPreferences(mid: Long) = Outcome.Success(ChatPreferences("", "", false, false, null, false))
            override suspend fun setChatPreference(mid: Long, action: ChatPreferenceAction, enabled: Boolean) = Outcome.Success(Unit)
        }
        val feedRepo = object : MessageFeedRepository {
            override suspend fun page(type: Int, cursor: MessageCursor?) = Outcome.Success(MessageFeedPage(emptyList(), null))
            override suspend fun followers(page: Int) = Outcome.Success(emptyList<MessageItem>())
            override suspend fun follow(mid: Long, follow: Boolean) = Outcome.Success(true)
            override suspend fun dynamic(id: String) = Outcome.Success(dynamicItem)
            override suspend fun dynamicByAlbum(albumId: String) = Outcome.Success(dynamicItem)
            override suspend fun delete(type: Int?, id: String) = Outcome.Success(Unit)
            override suspend fun notice(id: String, enabled: Boolean) = Outcome.Success(Unit)
        }
        return MessageStateFactory(
            privateChat = privateChatRepo,
            sessions = sessionsRepo,
            management = managementRepo,
            badge = MessageBadgeRepository { Outcome.Success(0) },
            feed = feedRepo,
            currentIdentity = identityProvider,
        )
    }

    @Test fun privateChatDraftsPersistWithinAccountAndClearOnReset() {
        val factory = factoryEnv()
        val first = factory.privateChat(chatSession)
        first.setDraft("未发送草稿")
        assertEquals("未发送草稿", factory.privateChat(chatSession).state.value.composer.draft)

        factory.readReceipts.markRead("1_2", talkerId = 2L, sessionType = 1)
        factory.reset()
        assertEquals("", factory.privateChat(chatSession).state.value.composer.draft)
        assertNull(factory.readReceipts.latest.value)
    }

    @Test fun acknowledgeInPrivateChatPropagatesReceiptToSessionsThroughFactoryBus() = runBlocking {
        val factory = factoryEnv()
        val sessions = factory.sessions()
        sessions.load()
        assertEquals(4, sessions.state.value.sessions.single().unread)

        val observer = launch(start = CoroutineStart.UNDISPATCHED) { sessions.observeReadReceipts() }
        val chat = factory.privateChat(chatSession)
        chat.load()
        yield()
        assertEquals(0, sessions.state.value.sessions.single().unread)
        observer.cancel()
    }

    @Test fun toolsResolveLikeTargetUsesInjectedDynamicRepositoryDirectly() = runBlocking {
        val dynamic = FeedItem(
            id = "888",
            author = FeedItemAuthor("作者", "", 1L),
            time = "刚刚",
            text = "内容",
            images = emptyList(),
            video = null,
            counts = FeedCounts(1, 1, 1),
        )
        val factory = factoryEnv(dynamicItem = dynamic)
        val tools = factory.tools(MessageTool.Likes("888", 1))
        val target = tools.resolveLikeTarget(
            MessageItem(
                id = "like-1",
                title = "标题",
                content = "",
                time = 0L,
                name = "",
                avatar = "",
                navigation = MessageNavigation(aid = 888L, businessId = 17, rootRpid = 11L, targetRpid = 22L),
            ),
        )
        assertEquals(ResolvedMessageTarget.Feed(dynamic, 11L, 22L), target)
    }
}
