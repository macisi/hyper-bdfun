package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.BgmRepository
import com.aritxonly.bdfun.core.domain.TopicRepository

internal class BiliBgmRepository(private val api: BiliApiContext) : BgmRepository {
    override suspend fun videoBgms(aid: Long, cid: Long) = biliOutcome { api.bgmMultipleList(aid, cid) }
    override suspend fun detail(musicId: String) = biliOutcome { api.bgmDetail(musicId) }
    override suspend fun recommendVideos(musicId: String) = biliOutcome { api.bgmRecommendVideos(musicId) }
    override suspend fun setWishListen(musicId: String, wish: Boolean) = biliOutcome { api.bgmSetWishListen(musicId, wish) }
}

internal class BiliTopicRepository(private val api: BiliApiContext) : TopicRepository {
    override suspend fun topDetails(topicId: Long) = biliOutcome { api.topicTopDetails(topicId) }
    override suspend fun feed(topicId: Long, sortBy: Int, offset: String, pageSize: Int) =
        biliOutcome { api.topicFeedPage(topicId, sortBy, offset, pageSize) }
    override suspend fun setTopicLike(topicId: Long, upMid: Long, like: Boolean) =
        biliOutcome { api.topicSetLike(topicId, upMid, like) }
    override suspend fun setTopicFavorite(topicId: Long, favorite: Boolean) =
        biliOutcome { api.topicSetFavorite(topicId, favorite) }
}
