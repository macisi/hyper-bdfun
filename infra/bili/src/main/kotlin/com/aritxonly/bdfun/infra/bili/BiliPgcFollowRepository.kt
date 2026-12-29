package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.PgcFollowRepository
import com.aritxonly.bdfun.core.model.pgc.PgcFollowPage
import com.aritxonly.bdfun.core.model.pgc.PgcFollowStatus
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType

class BiliPgcFollowRepository(private val backend: BiliBackend) : PgcFollowRepository {
    override suspend fun followingPage(
        type: PgcFollowType,
        status: PgcFollowStatus,
        page: Int,
        pageSize: Int,
    ) = biliOutcome<PgcFollowPage> {
        backend.pgcFollowingPage(
            page = page,
            pageSize = pageSize,
            type = type.apiValue,
            followStatus = status.apiValue,
        )
    }
}
