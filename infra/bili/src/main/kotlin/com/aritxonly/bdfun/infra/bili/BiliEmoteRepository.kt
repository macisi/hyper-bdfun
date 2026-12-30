package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.EmoteRepository

internal class BiliEmoteRepository(private val api: BiliApiContext) : EmoteRepository {
    override suspend fun replyEmotes() = biliOutcome { api.replyEmotes() }
}
