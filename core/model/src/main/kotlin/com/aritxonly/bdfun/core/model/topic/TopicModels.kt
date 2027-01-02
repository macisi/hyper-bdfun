package com.aritxonly.bdfun.core.model.topic

import com.aritxonly.bdfun.core.model.feed.FeedItem

/** 话题动态流排序选项（来自 `topic_sort_by_conf.all_sort_by`）。 */
data class TopicSortOption(
    val sortBy: Int,
    val label: String,
)

/** 话题发起人（`top_details.topic_creator`）。 */
data class TopicCreator(
    val uid: Long,
    val name: String,
    val face: String = "",
)

/** 话题统计数据。 */
data class TopicStats(
    val viewCount: Long = 0L,
    val discussCount: Long = 0L,
    val dynamicsCount: Long = 0L,
    val likeCount: Long = 0L,
    val favCount: Long = 0L,
    val shareCount: Long = 0L,
)

/** 话题顶部详情（`app.bilibili.com/x/topic/web/details/top`）。 */
data class TopicDetail(
    val id: Long,
    val name: String,
    val description: String = "",
    val stats: TopicStats = TopicStats(),
    val shareUrl: String = "",
    val backColorHex: String = "",
    val headImgUrl: String = "",
    val creator: TopicCreator? = null,
    val isLiked: Boolean = false,
    val isFaved: Boolean = false,
) {
    val viewCount get() = stats.viewCount
    val discussCount get() = stats.discussCount
    val dynamicsCount get() = stats.dynamicsCount
    val likeCount get() = stats.likeCount
    val favCount get() = stats.favCount
    val shareCount get() = stats.shareCount
}

/** 相关话题简项（来自 `feed/topic.related_topics`）。 */
data class RelatedTopicItem(
    val id: Long,
    val name: String,
    val jumpUrl: String = "",
)

/** 话题动态分页（`/x/polymer/web-dynamic/v1/feed/topic`）。 */
data class TopicFeedPage(
    val items: List<FeedItem>,
    val hasMore: Boolean,
    val offset: String,
    val sortOptions: List<TopicSortOption> = emptyList(),
    val defaultSortBy: Int = 2,
    val relatedTopics: List<RelatedTopicItem> = emptyList(),
)
