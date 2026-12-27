package com.aritxonly.bdfun.navigation

import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.navigation.Route

private val episodeBvidPattern = Regex("^ep(\\d+)$", RegexOption.IGNORE_CASE)

/** 历史/推荐接口对缺 BV 号的番剧会下发 `ep<epid>` 占位 bvid；它只能按 ep_id 打开。 */
internal fun episodeIdFromBvid(bvid: String): Long =
    episodeBvidPattern.matchEntire(bvid.trim())?.groupValues?.getOrNull(1)
        ?.toLongOrNull()?.takeIf { it > 0L } ?: 0L

/**
 * 列表/卡片进入视频页的统一路由。
 * 视频页按 Route.epId 分流 PGC 详情；漏传会把 ep 占位 bvid 当成普通稿件去请求。
 */
internal fun videoRoute(video: VideoItem, fromVideoPage: Boolean = false): Route.Video = Route.Video(
    bvid = video.bvid,
    aid = video.aid,
    snapshot = video,
    fromVideoPage = fromVideoPage,
    seekMs = if (video.extras.startPositionIsExplicit) video.startPositionMs.coerceAtLeast(1L) else 0L,
    epId = video.recommendationEpisodeId.takeIf { it > 0L } ?: episodeIdFromBvid(video.bvid),
)
