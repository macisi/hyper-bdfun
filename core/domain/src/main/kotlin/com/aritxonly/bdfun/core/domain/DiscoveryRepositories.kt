package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.music.BgmRecommendVideo
import com.aritxonly.bdfun.core.model.music.BgmTrackSummary
import com.aritxonly.bdfun.core.model.topic.TopicDetail
import com.aritxonly.bdfun.core.model.topic.TopicFeedPage

/** B 站视频 BGM 发现音乐仓储。 */
interface BgmRepository {
    suspend fun videoBgms(aid: Long, cid: Long): Outcome<List<BgmTrackSummary>>
    suspend fun detail(musicId: String): Outcome<BgmDetail>
    suspend fun recommendVideos(musicId: String): Outcome<List<BgmRecommendVideo>>
    suspend fun setWishListen(musicId: String, wish: Boolean): Outcome<Boolean>
}

/** B 站话题详情与话题动态流仓储。 */
interface TopicRepository {
    suspend fun topDetails(topicId: Long): Outcome<TopicDetail>
    suspend fun feed(
        topicId: Long,
        sortBy: Int,
        offset: String = "",
        pageSize: Int = 20,
    ): Outcome<TopicFeedPage>
    suspend fun setTopicLike(topicId: Long, upMid: Long, like: Boolean): Outcome<Boolean>
    suspend fun setTopicFavorite(topicId: Long, favorite: Boolean): Outcome<Boolean>
}
