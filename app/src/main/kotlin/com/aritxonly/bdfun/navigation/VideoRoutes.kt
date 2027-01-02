package com.aritxonly.bdfun.navigation

import com.aritxonly.bdfun.core.common.biliAidToBvid
import com.aritxonly.bdfun.core.model.video.VideoDimension
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.core.model.video.VideoStartPosition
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
    openedFromPlayer: Boolean = false,
    commentRoot: Long = video.extras.commentRootRpid,
    commentTarget: Long = video.extras.commentTargetRpid,
    seekMs: Long? = null,
    epId: Long = 0L,
    seasonId: Long = 0L,
): Route.Video = Route.Video(
    bvid = video.bvid,
    aid = video.aid,
    snapshot = video,
    openedFromPlayer = openedFromPlayer,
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
    openedFromPlayer: Boolean = false,
    commentRoot: Long = 0L,
    commentTarget: Long = 0L,
    seekMs: Long = 0L,
): Route.Video = Route.Video(
    bvid = bvid,
    aid = aid,
    snapshot = snapshot,
    openedFromPlayer = openedFromPlayer,
    commentRoot = commentRoot,
    commentTarget = commentTarget,
    seekMs = seekMs,
    epId = snapshot?.recommendationEpisodeId?.takeIf { it > 0L } ?: episodeIdFromBvid(bvid),
)

/**
 * 消息通知回到视频评论区的目标归一化：
 * 仅对 32 位 av 号本地换算 BV；64 位新 av 号（> Int.MAX_VALUE）保留 aid 交由详情接口换取 BV。
 */
internal fun commentVideoRoute(
    aid: Long,
    bvid: String,
    title: String,
    rootRpid: Long,
    targetRpid: Long,
    seekMs: Long = 0L,
    dimensionLookup: (String) -> VideoDimension? = { null },
): Route.Video? {
    val resolvedBvid = when {
        bvid.isNotBlank() -> bvid
        aid in 1L..Int.MAX_VALUE.toLong() -> biliAidToBvid(aid)
        else -> ""
    }
    if (aid <= 0L && resolvedBvid.isBlank()) return null
    val snapshot = if (resolvedBvid.isNotBlank()) VideoItem(
        bvid = resolvedBvid,
        aid = aid,
        title = title,
        cover = "",
        ownerName = "",
        ownerFace = "",
        ownerMid = 0L,
        play = 0L,
        danmaku = 0L,
        duration = 0,
        pubdate = 0L,
        extras = VideoItemExtras(
            startPosition = VideoStartPosition(seekMs),
            videoDimension = dimensionLookup(resolvedBvid) ?: VideoDimension(),
        ),
    ) else null
    return videoRoute(
        bvid = resolvedBvid,
        aid = aid,
        snapshot = snapshot,
        commentRoot = rootRpid.takeIf { it > 0L } ?: targetRpid,
        commentTarget = targetRpid,
        seekMs = seekMs,
    )
}
