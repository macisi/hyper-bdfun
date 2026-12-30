package com.aritxonly.bdfun.feature.message.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class MessageReadReceipt(
    val sessionId: String,
    val revision: Long,
    val talkerId: Long = 0L,
    val sessionType: Int = 0,
)

/**
 * 私信页把消息上报成已读之后，按会话 id 与 talkerId 广播一次回执，消息列表据此原地清掉这一条的未读。
 * 由账号级消息工厂持有同一总线实例；版本号保证同一会话读两次也各触发一次。
 */
internal class MessageReadReceiptBus {
    private var revision = 0L
    private val mutable = MutableStateFlow<MessageReadReceipt?>(null)
    val latest = mutable.asStateFlow()

    fun markRead(sessionId: String, talkerId: Long = 0L, sessionType: Int = 0) {
        if (sessionId.isEmpty() && talkerId <= 0L) return
        mutable.value = MessageReadReceipt(sessionId, ++revision, talkerId, sessionType)
    }

    /** 账号切换或测试清理时清空回执，避免跨号污染。 */
    fun reset() {
        revision = 0L
        mutable.value = null
    }
}
