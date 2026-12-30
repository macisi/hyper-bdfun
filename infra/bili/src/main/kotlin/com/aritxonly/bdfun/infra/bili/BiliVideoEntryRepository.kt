package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.VideoEntryRepository

internal class BiliVideoEntryRepository(private val api: BiliApiContext) : VideoEntryRepository {
    override suspend fun byBvid(bvid: String) = biliOutcome { api.view(bvid) }
    override suspend fun byAid(aid: Long) = biliOutcome { api.viewByAid(aid) }
}
