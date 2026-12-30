package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.VideoPlaybackRepository
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.model.video.VideoDetail

internal class BiliVideoPlaybackRepository(private val api: BiliApiContext) : VideoPlaybackRepository {
    override suspend fun playInfo(request: VideoStreamRequest) = biliOutcome {
        api.resolvePlayInfo(
            request.detail,
            request.quality,
            request.cid,
            request.durationSec,
            request.codecPreference,
            request.cdnService,
        )
    }

    override suspend fun danmaku(cid: Long, durationSec: Int) = biliOutcome { api.danmaku(cid, durationSec) }

    override suspend fun resumePosition(detail: VideoDetail) =
        biliOutcome { api.cloudResumePositionMs(detail.aid, detail.cid, detail.duration) }
}
