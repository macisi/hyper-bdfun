package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.DynamicReportReason
import com.aritxonly.bdfun.core.domain.FeedDetailRepository
import com.aritxonly.bdfun.core.model.user.isFollowedRelationAttribute

internal class BiliFeedDetailRepository(private val api: BiliApiContext) : FeedDetailRepository {
    override suspend fun detail(id: String) = biliOutcome { api.dynamicDetail(id) }
    override suspend fun userIpLocation(mid: Long) = biliOutcome { api.userIpLocation(mid) }
    override suspend fun like(id: String, liked: Boolean) = biliOutcome { api.likeFeed(id, liked) }
    override suspend fun favorite(id: String, saved: Boolean) = biliOutcome { api.favoriteDynamic(id, saved) }
    override suspend fun repost(id: String, message: String) = biliOutcome { api.repostDynamic(id, message) }
    override suspend fun isFollowing(mid: Long) = biliOutcome { api.relation(mid)?.let(::isFollowedRelationAttribute) }
    override suspend fun follow(mid: Long, followed: Boolean) = biliOutcome { api.followUser(mid, followed) }
    override suspend fun reportDynamic(dynamicId: String, accusedMid: Long, reason: DynamicReportReason) =
        biliOutcome { api.reportDynamic(dynamicId, accusedMid, reason) }
}
