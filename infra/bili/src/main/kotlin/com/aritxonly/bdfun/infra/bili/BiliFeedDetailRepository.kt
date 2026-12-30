package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.FeedDetailRepository

internal class BiliFeedDetailRepository(private val api: BiliApiContext) : FeedDetailRepository {
    override suspend fun detail(id: String) = biliOutcome { api.dynamicDetail(id) }
    override suspend fun userIpLocation(mid: Long) = biliOutcome { api.userIpLocation(mid) }
    override suspend fun like(id: String, liked: Boolean) = biliOutcome { api.likeFeed(id, liked) }
    override suspend fun favorite(id: String, saved: Boolean) = biliOutcome { api.favoriteDynamic(id, saved) }
    override suspend fun repost(id: String, message: String) = biliOutcome { api.repostDynamic(id, message) }
}
