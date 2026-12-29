package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras

/** 历史页分类胶囊：按接口 history.business 归组，未知来源仍按普通视频展示。 */
internal enum class HistoryCategory(val label: String) {
    All("全部"), Video("视频"), Article("专栏"), Live("直播"), Bangumi("番剧"), Cinema("影视"),
}

internal fun HistoryItem.historyCategory(): HistoryCategory = when (business.lowercase()) {
    "article", "article-list", "opus" -> HistoryCategory.Article
    "live" -> HistoryCategory.Live
    "pgc", "bangumi" -> HistoryCategory.Bangumi
    "cinema", "movie", "film", "tv" -> HistoryCategory.Cinema
    else -> HistoryCategory.Video
}

internal fun HistoryItem.externalWebUrl(): String? {
    if (uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)) {
        return uri
    }
    if (aid <= 0L) return null
    return when (business.lowercase()) {
        "article" -> "https://www.bilibili.com/read/cv$aid"
        "article-list" -> "https://www.bilibili.com/read/readlist/rl$aid"
        "opus" -> "https://www.bilibili.com/opus/$aid"
        else -> null
    }
}

internal fun HistoryItem.toVideoItem(): VideoItem = VideoItem(
    bvid = bvid, aid = aid, title = title, cover = cover, ownerName = author,
    ownerFace = "", ownerMid = ownerMid, play = play.toLong(), danmaku = danmaku.toLong(),
    duration = duration, pubdate = viewedAt,
    // PGC 历史必须带 epId 入口，详情页才会按整季拉剧集并定位到这张历史对应的那一集。
    extras = VideoItemExtras(
        cid = cid, isCharge = isCharge, recommendationEpisodeId = epId,
        startPosition = com.aritxonly.bdfun.core.model.video.VideoStartPosition(if (epId > 0) progress.coerceAtLeast(0) * 1000L else 0L),
    ),
)
