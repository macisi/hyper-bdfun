package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.pgc.PgcFollowPage
import com.aritxonly.bdfun.core.model.pgc.PgcFollowStatus
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType

interface PgcFollowRepository {
    suspend fun followingPage(
        type: PgcFollowType,
        status: PgcFollowStatus = PgcFollowStatus.All,
        page: Int = 1,
        pageSize: Int = 30,
    ): Outcome<PgcFollowPage>
}
