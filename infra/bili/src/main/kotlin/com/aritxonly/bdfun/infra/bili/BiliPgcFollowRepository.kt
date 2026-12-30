package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.PgcFollowRepository
import com.aritxonly.bdfun.core.model.pgc.PgcFollowPage
import com.aritxonly.bdfun.core.model.pgc.PgcFollowStatus
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType

internal class BiliPgcFollowRepository(private val api: BiliApiContext) : PgcFollowRepository {
    override suspend fun followingPage(
        type: PgcFollowType,
        status: PgcFollowStatus,
        page: Int,
        pageSize: Int,
    ) = biliOutcome<PgcFollowPage> {
        api.pgcFollowingPage(
            page = page,
            pageSize = pageSize,
            type = type.apiValue,
            followStatus = status.apiValue,
        )
    }
}
