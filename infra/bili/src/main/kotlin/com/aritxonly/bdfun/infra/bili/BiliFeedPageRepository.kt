package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.DynamicReportReason
import com.aritxonly.bdfun.core.domain.FeedPageRepository

internal class BiliFeedPageRepository(private val api: BiliApiContext) : FeedPageRepository {
    override suspend fun dynamicPage(type: String, offset: String, hostMid: Long?) =
        biliOutcome { api.dynamicPage(type, offset, hostMid) }
    override suspend fun dynamicPortal() = biliOutcome { api.dynamicPortal() }
    override suspend fun dynamicUpList(offset: String) = biliOutcome { api.dynamicUpList(offset) }
    override suspend fun likeFeed(id: String, like: Boolean) = biliOutcome { api.likeFeed(id, like) }
    override suspend fun reportDynamic(dynamicId: String, accusedMid: Long, reason: DynamicReportReason) =
        biliOutcome { api.reportDynamic(dynamicId, accusedMid, reason) }
}
