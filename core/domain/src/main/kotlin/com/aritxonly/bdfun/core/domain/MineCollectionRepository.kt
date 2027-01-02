package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem

interface MineCollectionRepository {
    suspend fun recentLikes(mid: Long, page: Int): Outcome<List<VideoItem>>
    suspend fun subscriptions(mid: Long, page: Int): Outcome<Pair<List<FavoriteFolder>, Boolean>>
    suspend fun firstSeasonVideo(seasonId: Long): Outcome<VideoItem?>
}
