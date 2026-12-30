package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.PgcRankRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiRankTab

/** 番剧页排行榜的仓储实现：只加错误映射，不复制请求逻辑。 */
internal class BiliPgcRankRepository(private val api: BiliApiContext) : PgcRankRepository {
    override suspend fun tabs(indexId: Int) = biliOutcome { api.pgcRankTabs(indexId) }

    override suspend fun board(tab: BangumiRankTab) = biliOutcome { api.pgcRankBoard(tab) }

    override suspend fun vipSeasons(seasonType: Int) = biliOutcome { api.pgcRankVipSeasons(seasonType) }
}
