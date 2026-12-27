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
 * 显式传入的 seekMs/epId/seasonId 优先于快照推断，供评论定位与番剧入口复用。
 */
internal fun videoRoute(
    video: VideoItem,
    fromVideoPage: Boolean = false,
    commentRoot: Long = 0L,
    commentTarget: Long = 0L,
    seekMs: Long? = null,
    epId: Long = 0L,
    seasonId: Long = 0L,
): Route.Video = Route.Video(
    bvid = video.bvid,
    aid = video.aid,
    snapshot = video,
    fromVideoPage = fromVideoPage,
    commentRoot = commentRoot,
    commentTarget = commentTarget,
    seekMs = seekMs ?: if (video.extras.startPositionIsExplicit) {
        video.startPositionMs.coerceAtLeast(1L)
    } else {
        0L
    },
    epId = epId.takeIf { it > 0L }
        ?: video.recommendationEpisodeId.takeIf { it > 0L }
        ?: episodeIdFromBvid(video.bvid),
    seasonId = seasonId,
)

/**
 * 只有视频标识的系统入口/移交入口；快照可缺省，占位 ep<id> 同样恢复 epId。
 */
internal fun videoRoute(
    bvid: String,
    aid: Long = 0L,
    snapshot: VideoItem? = null,
    fromVideoPage: Boolean = false,
    commentRoot: Long = 0L,
    commentTarget: Long = 0L,
    seekMs: Long = 0L,
): Route.Video = Route.Video(
    bvid = bvid,
    aid = aid,
    snapshot = snapshot,
    fromVideoPage = fromVideoPage,
    commentRoot = commentRoot,
    commentTarget = commentTarget,
    seekMs = seekMs,
    epId = snapshot?.recommendationEpisodeId?.takeIf { it > 0L } ?: episodeIdFromBvid(bvid),
)
