package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.DanmakuPost
import com.aritxonly.bdfun.core.domain.VideoMetadataRepository

internal class BiliVideoMetadataRepository(private val api: BiliApiContext) : VideoMetadataRepository {
    override suspend fun reportDanmaku(report: com.aritxonly.bdfun.core.domain.DanmakuReport) = biliOutcome { api.reportDanmaku(report) }
    override suspend fun danmakuVotes(cid: Long, ids: List<Long>) = biliOutcome { api.danmakuVotes(cid, ids) }
    override suspend fun likeDanmaku(cid: Long, id: Long, like: Boolean) = biliOutcome {
        api.likeDanmaku(cid, id, like)
    }
    override suspend fun relation(mid: Long) = biliOutcome { api.relation(mid) }
    override suspend fun relations(mids: List<Long>) = biliOutcome { api.relations(mids) }
    override suspend fun followers(mid: Long) = biliOutcome { api.relationStat(mid).second }
    override suspend fun videoCount(mid: Long) = biliOutcome { api.upVideoCount(mid) }
    override suspend fun online(aid: Long, cid: Long) = biliOutcome { api.onlineTotal(aid, cid) }
    override suspend fun tags(bvid: String, cid: Long) = biliOutcome { api.videoTags(bvid, cid) }
    override suspend fun chapters(aid: Long, cid: Long) = biliOutcome { api.chapters(aid, cid) }
    override suspend fun aiSummary(bvid: String, cid: Long, upMid: Long) = biliOutcome { api.aiSummary(bvid, cid, upMid) }
    override suspend fun subtitles(aid: Long, cid: Long) = biliOutcome { api.subtitles(aid, cid) }
    override suspend fun subtitleCues(url: String) = biliOutcome { api.subtitleCues(url) }
    override suspend fun sendDanmaku(post: DanmakuPost) = biliOutcome {
        api.sendDanmaku(post.cid, post.bvid, post.text, post.progressMs, post.mode, post.fontSize, post.color, post.aid, post.appearance)
    }
    override suspend fun recallDanmaku(cid: Long, id: Long) = biliOutcome { api.recallDanmaku(cid, id) }
    override suspend fun specialDanmaku(aid: Long, cid: Long) = biliOutcome { api.specialDanmaku(aid, cid) }
    override suspend fun danmakuCommands(aid: Long, cid: Long) = biliOutcome { api.danmakuCommands(aid, cid) }
    override suspend fun submitDanmakuCommand(selection: com.aritxonly.bdfun.core.domain.DanmakuCommandSelection) =
        biliOutcome { api.submitDanmakuCommand(selection) }
    override suspend fun danmakuVoteCounts(voteId: Long) = biliOutcome { api.danmakuVoteCounts(voteId) }
    override suspend fun danmakuRules() = biliOutcome { api.danmakuRules() }
    override suspend fun addDanmakuRule(kind: com.aritxonly.bdfun.core.domain.DanmakuRuleKind, value: String) =
        biliOutcome { api.addDanmakuRule(kind, value) }
    override suspend fun syncDanmakuConfig(config: com.aritxonly.bdfun.core.domain.DanmakuCloudConfig) =
        biliOutcome { api.syncDanmakuConfig(config) }
    override suspend fun deleteDanmakuRule(id: Long) = biliOutcome { api.deleteDanmakuRule(id) }
}
