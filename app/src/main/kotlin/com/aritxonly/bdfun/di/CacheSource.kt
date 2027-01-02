package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.model.cache.CachedVideo
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.infra.bili.BiliData

/** 重试时跳过播放预加载缓存，避免再次使用旧的签名地址。 */
internal suspend fun refreshCacheSource(
    bili: BiliData,
    entry: CachedVideo,
    codecPreference: String,
    cdnService: String,
    identity: () -> Any?,
): PlayInfo {
    val owner = identity()
    val detailResult = if (entry.video.epId > 0L) {
        bili.video.pgcEpisode(entry.video.epId, 0L)
    } else {
        bili.video.videoDetail(entry.bvid)
    }
    val detail = when (detailResult) {
        is Outcome.Success -> detailResult.value
        is Outcome.Failure -> error("获取视频信息失败，请稍后重试")
    }
    check(detail.bvid == entry.bvid && (detail.cid == entry.cid || detail.pages.any { it.cid == entry.cid })) {
        "原分集不可用，请回到视频页重新选择"
    }
    val infoResult = bili.videoPlayback.playInfo(
        VideoStreamRequest(
            detail = detail,
            quality = entry.qualityId,
            cid = entry.cid,
            durationSec = entry.durationSec,
            codecPreference = codecPreference,
            cdnService = cdnService,
        ),
    )
    val info = when (infoResult) {
        is Outcome.Success -> infoResult.value
        is Outcome.Failure -> error("获取下载地址失败，请稍后重试")
    }
    check(identity() == owner) { "账号已切换，请重新下载" }
    return info
}
