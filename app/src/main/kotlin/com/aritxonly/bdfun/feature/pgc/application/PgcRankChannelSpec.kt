package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PgcRankRepository
import com.aritxonly.bdfun.core.model.pgc.PgcRankChannel

/** 频道级排行榜配置：收拢 indexIds、seasonTypes 与可选分类筛选规则。 */
internal data class PgcRankChannelSpec(
    val indexIds: List<Int> = emptyList(),
    val seasonTypes: List<Int> = emptyList(),
    val sectionSpecs: List<BangumiRankSectionSpec> = emptyList(),
)

internal val CinemaRankSectionSpecs = listOf(
    BangumiRankSectionSpec("电影榜", 2),
    BangumiRankSectionSpec("电视剧榜", 5),
    BangumiRankSectionSpec("纪录片榜", 3),
    BangumiRankSectionSpec("综艺榜", 7),
    BangumiRankSectionSpec("动画榜", 2, "动画"),
    BangumiRankSectionSpec("喜剧榜", 2, "喜剧"),
    BangumiRankSectionSpec("动作榜", 2, "动作"),
)

internal fun PgcRankChannel.toSpec(): PgcRankChannelSpec = when (this) {
    PgcRankChannel.Bangumi -> PgcRankChannelSpec(
        indexIds = listOf(1, 4),
        seasonTypes = listOf(1, 4),
    )
    PgcRankChannel.Cinema -> PgcRankChannelSpec(
        indexIds = listOf(2, 5, 3, 7),
        seasonTypes = listOf(2, 5, 3, 7),
        sectionSpecs = CinemaRankSectionSpecs,
    )
    PgcRankChannel.None -> PgcRankChannelSpec()
}

internal data class VipSeasonsFetch(
    val ids: Set<Long>,
    val allSucceeded: Boolean,
    val anySucceeded: Boolean,
)

internal suspend fun PgcRankRepository.fetchVipSeasons(seasonTypes: List<Int>): VipSeasonsFetch {
    if (seasonTypes.isEmpty()) {
        return VipSeasonsFetch(ids = emptySet(), allSucceeded = false, anySucceeded = false)
    }
    val ids = HashSet<Long>()
    var successCount = 0
    for (seasonType in seasonTypes) {
        when (val vip = vipSeasons(seasonType)) {
            is Outcome.Success -> {
                successCount++
                ids += vip.value
            }
            is Outcome.Failure -> Unit
        }
    }
    return VipSeasonsFetch(
        ids = ids,
        allSucceeded = successCount == seasonTypes.size,
        anySucceeded = successCount > 0,
    )
}

/** 仅当全部 seasonType 成功时全量替换，部分成功增量合并，全失败则保留缓存以防刷掉 VIP 角标。 */
internal fun VipSeasonsFetch.mergeInto(existing: Set<Long>): Set<Long> = when {
    allSucceeded -> ids
    anySucceeded -> existing + ids
    else -> existing
}
