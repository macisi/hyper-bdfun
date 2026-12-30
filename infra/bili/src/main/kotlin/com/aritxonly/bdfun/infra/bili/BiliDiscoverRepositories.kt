package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.LiveDiscoverRepository
import com.aritxonly.bdfun.core.domain.PgcDiscoverRepository
import com.aritxonly.bdfun.core.model.home.HomeChannel
import com.aritxonly.bdfun.core.model.live.LiveCard
import com.aritxonly.bdfun.core.model.live.LiveFollower
import com.aritxonly.bdfun.core.model.live.LiveHome
import com.aritxonly.bdfun.core.model.pgc.BangumiCard
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** 首页直播段：包装 infra:bili 里的 PiliPlus 同款接口。 */
internal class BiliLiveDiscoverRepository(private val api: BiliApiContext) : LiveDiscoverRepository {
    override suspend fun home(page: Int): com.aritxonly.bdfun.core.common.Outcome<LiveHome> =
        biliOutcome { api.liveHome(page) }

    override suspend fun list(page: Int, parentAreaId: Long, areaId: Long): com.aritxonly.bdfun.core.common.Outcome<List<LiveCard>> =
        biliOutcome { api.liveRecommend(page, parentAreaId, areaId) }

    override suspend fun followers(): com.aritxonly.bdfun.core.common.Outcome<List<LiveFollower>> =
        biliOutcome { api.liveFollowers() }
}

/** 首页「番剧 / 影视」段：最近追番/追剧 + 推荐 + 时间表。 */
internal class BiliPgcDiscoverRepository(
    private val api: BiliApiContext,
    private val cinema: Boolean = false,
) : PgcDiscoverRepository {
    override suspend fun following(page: Int): com.aritxonly.bdfun.core.common.Outcome<List<BangumiCard>> =
        biliOutcome { api.pgcFollowing(page, type = if (cinema) CINEMA_FOLLOW_TYPE else 1) }

    override suspend fun recommend(page: Int): com.aritxonly.bdfun.core.common.Outcome<List<BangumiCard>> =
        biliOutcome {
            if (!cinema) return@biliOutcome api.pgcIndex(page)
            val pages = coroutineScope {
                CINEMA_SEASON_TYPES.map { type ->
                    async { api.pgcIndex(page, seasonType = type) }
                }.awaitAll()
            }
            interleaveCinemaCards(pages)
        }

    override suspend fun timeline(): com.aritxonly.bdfun.core.common.Outcome<List<BangumiCard>> =
        biliOutcome {
            val types = if (cinema) CINEMA_SEASON_TYPES else BANGUMI_TIMELINE_TYPES
            coroutineScope {
                types.map { type -> async { api.pgcTimeline(type) } }.awaitAll()
            }.flatten().distinctBy { it.seasonId }
        }

    override suspend fun seasonIntro(seasonId: Long): com.aritxonly.bdfun.core.common.Outcome<String> =
        biliOutcome { api.pgcSeasonIntroText(seasonId) }

    override suspend fun banners() =
        biliOutcome { api.pgcHomeBanners(if (cinema) HomeChannel.Cinema else HomeChannel.Bangumi) }
}

private val BANGUMI_TIMELINE_TYPES = listOf(1, 4)

/** 影视追剧列表的 type（番剧是 1）。 */
private const val CINEMA_FOLLOW_TYPE = 2

/** 影视聚合的类型：电影、电视剧、纪录片、综艺。 */
private val CINEMA_SEASON_TYPES = listOf(2, 5, 3, 7)

/** 每页按类型轮流取一张，再按 seasonId 去重；顺序稳定，分页追加不会跳位。 */
internal fun interleaveCinemaCards(pages: List<List<BangumiCard>>): List<BangumiCard> {
    if (pages.isEmpty()) return emptyList()
    val result = ArrayList<BangumiCard>(pages.sumOf { it.size })
    val seen = HashSet<Long>()
    val longest = pages.maxOf { it.size }
    for (index in 0 until longest) {
        for (page in pages) {
            val card = page.getOrNull(index) ?: continue
            if (seen.add(card.seasonId)) result += card
        }
    }
    return result
}

/** 详情页一句话简介：换行压平并截断；接口没有 evaluate 时退回 subtitle。 */
private suspend fun BiliApiContext.pgcSeasonIntroText(seasonId: Long): String {
    val season = pgcSeason(seasonId)
    return season.evaluate.replace('\n', ' ').trim().take(52).ifBlank { season.subtitle }
}
