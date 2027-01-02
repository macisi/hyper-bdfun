package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.topic.TopicDetail
import com.aritxonly.bdfun.core.model.topic.TopicFeedPage
import com.aritxonly.bdfun.infra.bili.mapper.mapTopicDetail
import com.aritxonly.bdfun.infra.bili.mapper.mapTopicFeedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 话题顶部详情（使用公开的 app.bilibili.com Web 聚合接口，游客也可访问）。 */
internal suspend fun BiliApiContext.topicTopDetails(topicId: Long): TopicDetail =
    withContext(Dispatchers.IO) {
        val data = dataRequest(
            "/x/topic/web/details/top",
            mapOf("topic_id" to topicId.toString()),
            base = BILI_APP_API,
        )
        mapTopicDetail(topicId, data)
    }

/** 话题动态分页列表（热门 sort_by=2 / 最新 sort_by=3）。 */
internal suspend fun BiliApiContext.topicFeedPage(
    topicId: Long,
    sortBy: Int,
    offset: String,
    pageSize: Int,
): TopicFeedPage = withContext(Dispatchers.IO) {
    val params = buildMap {
        put("topic_id", topicId.toString())
        put("sort_by", sortBy.toString())
        put("page_size", pageSize.coerceIn(1, 30).toString())
        put("source", "Web")
        put("features", "itemOpusStyle,listOnlyfans,opusBigCover,onlyfansVote")
        if (offset.isNotBlank()) put("offset", offset)
    }
    val data = dataRequest(
        "/x/polymer/web-dynamic/v1/feed/topic",
        params,
        referer = "https://www.bilibili.com/",
    )
    mapTopicFeedPage(data).also { prefetchFeedDimensions(it.items) }
}

/** 切换话题点赞状态（`action=1` 点赞，`action=2` 取消；需登录 + CSRF）。 */
internal suspend fun BiliApiContext.topicSetLike(topicId: Long, upMid: Long, like: Boolean): Boolean =
    withContext(Dispatchers.IO) {
        if (topicId <= 0L) throw BiliException(-400, "缺少话题 ID")
        if (csrf.isBlank()) throw BiliException(-101, "请先登录")
        postRequest(
            "/x/topic/like",
            mapOf(
                "topic_id" to topicId.toString(),
                "up_mid" to upMid.coerceAtLeast(0L).toString(),
                "action" to if (like) "1" else "2",
                "business" to "topic",
                "csrf" to csrf,
            ),
        )
        true
    }

/** 切换话题收藏状态（`/x/topic/fav/sub/add` 或 `/cancel`；需登录 + CSRF）。 */
internal suspend fun BiliApiContext.topicSetFavorite(topicId: Long, favorite: Boolean): Boolean =
    withContext(Dispatchers.IO) {
        if (topicId <= 0L) throw BiliException(-400, "缺少话题 ID")
        if (csrf.isBlank()) throw BiliException(-101, "请先登录")
        postRequest(
            if (favorite) "/x/topic/fav/sub/add" else "/x/topic/fav/sub/cancel",
            mapOf(
                "topic_id" to topicId.toString(),
                "csrf" to csrf,
            ),
        )
        true
    }
