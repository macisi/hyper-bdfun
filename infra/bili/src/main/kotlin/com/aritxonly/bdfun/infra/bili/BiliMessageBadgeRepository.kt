package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.MessageBadgeRepository

internal class BiliMessageBadgeRepository(private val api: BiliApiContext) : MessageBadgeRepository {
    override suspend fun unreadCount() = biliOutcome { api.messageUnreadCount() }
}
