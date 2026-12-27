package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.data.VideoItem
import com.aritxonly.bdfun.navigation.episodeIdFromBvid

/** 视频页入参快照：commentRequest = (root, target, seek)。 */
internal data class VideoActivityScene(
    val video: VideoItem,
    val commentRequest: Triple<Long, Long, Long>,
    /** PGC 入口的 ep_id；普通稿件为 0。 */
    val epId: Long = 0L,
    val seasonId: Long = 0L,
)

/** 路由优先；旧入口漏传时从快照或历史占位 bvid 恢复，避免把 ep 号当普通稿件请求。 */
internal fun resolveVideoEpisodeId(routeEpId: Long, video: VideoItem): Long =
    routeEpId.takeIf { it > 0L }
        ?: video.recommendationEpisodeId.takeIf { it > 0L }
        ?: episodeIdFromBvid(video.bvid)
