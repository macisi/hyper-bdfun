package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.MineRepository

internal class BiliMineRepository(private val api: BiliApiContext) : MineRepository {
    override suspend fun profile() = biliOutcome { api.nav() }
    override suspend fun relationStat(mid: Long) = biliOutcome { api.relationStat(mid) }
    // 头图只依赖 /x/v2/space 的装扮字段：不再借道整包 space()，acc/info 被风控时也不会把图弄丢。
    override suspend fun decoration(mid: Long) = biliOutcome { api.spaceBannerDecoration(mid) }
    override suspend fun likes(mid: Long) = biliOutcome { api.userLikes(mid) }
}
