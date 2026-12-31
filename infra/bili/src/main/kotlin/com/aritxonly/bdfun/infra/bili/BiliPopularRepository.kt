package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PopularRepository
import com.aritxonly.bdfun.core.model.video.PopularPage
import com.aritxonly.bdfun.core.model.video.VideoItem

/** 首页「热门」段：综合热门走 `/x/web-interface/popular`（pn/ps 分页），排行榜走 `/x/web-interface/ranking/v2`。 */
internal class BiliPopularRepository(private val api: BiliApiContext) : PopularRepository {
    override suspend fun page(page: Int): Outcome<PopularPage> = biliOutcome { api.popular(page) }

    override suspend fun ranking(rid: Int): Outcome<List<VideoItem>> = biliOutcome { api.ranking(rid) }
}
