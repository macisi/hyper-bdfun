package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.video.PopularPage
import com.aritxonly.bdfun.core.model.video.VideoItem

/**
 * 首页「热门」段的读取接口。
 *
 * 综合热门走 `/x/web-interface/popular`（pn/ps 分页），全站排行榜走 `/x/web-interface/ranking/v2`。
 * 实现放在 infra:bili，页面只依赖这一层。
 */
interface PopularRepository {
    suspend fun page(page: Int = 1): Outcome<PopularPage>

    suspend fun ranking(rid: Int = 0): Outcome<List<VideoItem>> = Outcome.Success(emptyList())
}
