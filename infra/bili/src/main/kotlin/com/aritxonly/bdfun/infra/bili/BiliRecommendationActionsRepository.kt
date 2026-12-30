package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.RecommendationActionsRepository
import com.aritxonly.bdfun.core.model.video.RecommendationReason
import com.aritxonly.bdfun.core.model.video.VideoItem

internal class BiliRecommendationActionsRepository(private val api: BiliApiContext) : RecommendationActionsRepository {
    override suspend fun addWatchLater(aid: Long) = biliOutcome { api.addWatchLater(aid) }
    override suspend fun dislike(video: VideoItem, reason: RecommendationReason) =
        biliOutcome { api.dislikeRecommendation(video, reason) }
    override suspend fun cancelDislike(video: VideoItem, reason: RecommendationReason) =
        biliOutcome { api.cancelDislikeRecommendation(video, reason) }
}
