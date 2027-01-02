package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.MineCollectionRepository
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem

internal class BiliMineCollectionRepository(
    private val api: BiliApiContext,
) : MineCollectionRepository {
    override suspend fun recentLikes(mid: Long, page: Int): Outcome<List<VideoItem>> =
        biliOutcome { api.recentLikes(mid, page) }

    override suspend fun subscriptions(mid: Long, page: Int): Outcome<Pair<List<FavoriteFolder>, Boolean>> =
        biliOutcome { api.subscriptions(mid, page) }

    override suspend fun firstSeasonVideo(seasonId: Long): Outcome<VideoItem?> =
        biliOutcome { api.firstSeasonVideo(seasonId) }
}
