package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.PlaybackHistoryRepository
import com.aritxonly.bdfun.core.domain.PlaybackHistoryReport
import com.aritxonly.bdfun.core.domain.SponsorRepository

internal class BiliPlaybackTrackingRepository(private val api: BiliApiContext) : PlaybackHistoryRepository, SponsorRepository {
    override suspend fun reportHistory(report: PlaybackHistoryReport) = biliOutcome {
        api.reportHistory(report); Unit
    }
    override suspend fun segments(bvid: String, cid: Long) = biliOutcome { api.sponsorSegments(bvid, cid) }
}
