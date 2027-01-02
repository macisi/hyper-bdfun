package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.topic.RelatedTopicItem
import com.aritxonly.bdfun.core.model.topic.TopicCreator
import com.aritxonly.bdfun.core.model.topic.TopicDetail
import com.aritxonly.bdfun.core.model.topic.TopicFeedPage
import com.aritxonly.bdfun.core.model.topic.TopicSortOption
import com.aritxonly.bdfun.core.model.topic.TopicStats
import com.aritxonly.bdfun.infra.bili.biliAvatar
import com.aritxonly.bdfun.infra.bili.biliImage
import org.json.JSONArray
import org.json.JSONObject

/** 解析 `app.bilibili.com/x/topic/web/details/top` 的 `data`。 */
internal fun mapTopicDetail(topicId: Long, data: JSONObject?): TopicDetail {
    val top = data?.optJSONObject("top_details") ?: return TopicDetail(id = topicId, name = "")
    val item = top.optJSONObject("topic_item")
    val creatorObj = top.optJSONObject("topic_creator")
    val creator = creatorObj?.let {
        val name = it.s("name").trim()
        val uid = it.optLong("uid", 0L)
        if (uid <= 0L && name.isEmpty()) null
        else TopicCreator(uid = uid, name = name, face = biliAvatar(it.s("face"), 96))
    }
    return TopicDetail(
        id = item?.optLong("id", topicId)?.takeIf { it > 0L } ?: topicId,
        name = item?.s("name")?.trim().orEmpty(),
        description = item?.s("description")?.trim().orEmpty(),
        stats = TopicStats(
            viewCount = item?.optLong("view", 0L)?.coerceAtLeast(0L) ?: 0L,
            discussCount = item?.optLong("discuss", 0L)?.coerceAtLeast(0L) ?: 0L,
            dynamicsCount = item?.optLong("dynamics", 0L)?.coerceAtLeast(0L) ?: 0L,
            likeCount = item?.optLong("like", 0L)?.coerceAtLeast(0L) ?: 0L,
            favCount = item?.optLong("fav", 0L)?.coerceAtLeast(0L) ?: 0L,
            shareCount = item?.optLong("share", 0L)?.coerceAtLeast(0L) ?: 0L,
        ),
        shareUrl = item?.s("share_url")?.trim().orEmpty()
            .ifBlank { item?.s("jump_url")?.trim().orEmpty() },
        backColorHex = item?.s("back_color")?.trim().orEmpty()
            .ifBlank { top.s("head_img_backcolor").trim() },
        headImgUrl = biliImage(top.s("head_img_url"), 720),
        creator = creator,
        isLiked = item?.optBoolean("is_like", false) == true || top.optBoolean("is_like", false),
        isFaved = item?.optBoolean("is_fav", false) == true || top.optBoolean("is_fav", false),
    )
}

/**
 * 解析 `/x/polymer/web-dynamic/v1/feed/topic` 的 `data`。
 * 直接复用 `parseFeedItem` 解析 `dynamic_card_item`，并防止 `has_more=true` 且 `offset` 为空导致死循环翻页。
 */
internal fun mapTopicFeedPage(data: JSONObject?): TopicFeedPage {
    val cardList = data?.optJSONObject("topic_card_list")
        ?: return TopicFeedPage(emptyList(), hasMore = false, offset = "")
    val rawItems = cardList.optJSONArray("items")
    val items = buildList {
        if (rawItems != null) {
            for (i in 0 until rawItems.length()) {
                val entry = rawItems.optJSONObject(i) ?: continue
                val topicType = entry.s("topic_type")
                if (topicType.isNotBlank() && topicType != "DYNAMIC") continue
                val card = entry.optJSONObject("dynamic_card_item") ?: continue
                val parsed = parseFeedItem(card) ?: continue
                if (parsed.id.isNotBlank()) add(parsed)
            }
        }
    }
    val offset = cardList.s("offset").trim()
    val sortConf = cardList.optJSONObject("topic_sort_by_conf")
    val sortOptions = mapTopicSortOptions(sortConf?.optJSONArray("all_sort_by"))
    val defaultSort = sortConf?.optInt("default_sort_by", 2) ?: 2
    return TopicFeedPage(
        items = items,
        hasMore = cardList.optBoolean("has_more", false) && offset.isNotBlank(),
        offset = offset,
        sortOptions = sortOptions,
        defaultSortBy = defaultSort,
        relatedTopics = mapRelatedTopics(data.opt("related_topics")),
    )
}

private fun mapRelatedTopics(raw: Any?): List<RelatedTopicItem> {
    val array = when (raw) {
        is JSONArray -> raw
        is JSONObject -> raw.optJSONArray("topic_items") ?: raw.optJSONArray("topics")
        else -> null
    } ?: return emptyList()
    return buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optLong("id", 0L).takeIf { it > 0L } ?: item.optLong("topic_id", 0L)
            val name = item.s("name").ifBlank { item.s("topic_name") }.trim()
            if (id <= 0L || name.isEmpty()) continue
            add(RelatedTopicItem(id = id, name = name, jumpUrl = item.s("jump_url").trim()))
        }
    }.distinctBy { it.id }
}

private fun mapTopicSortOptions(array: JSONArray?): List<TopicSortOption> {
    if (array == null) return emptyList()
    return buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val label = item.s("sort_name").trim()
            if (label.isEmpty()) continue
            add(TopicSortOption(sortBy = item.optInt("sort_by", 2), label = label))
        }
    }
}
