package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.LiveRepository

internal class BiliLiveRepository(private val api: BiliApiContext) : LiveRepository {
    override suspend fun viewers(roomId: Long, uid: Long, daily: Boolean) =
        biliOutcome { api.liveViewers(roomId, uid, daily) }
    override suspend fun gifts(roomId: Long) = biliOutcome { api.liveGifts(roomId) }
    override suspend fun history(roomId: Long) = biliOutcome { api.liveHistory(roomId) }
    override suspend fun recommendations() = biliOutcome { api.liveRecommend() }
    override suspend fun relation(uid: Long) = biliOutcome { api.relation(uid) }
    override suspend fun follow(uid: Long, enabled: Boolean) = biliOutcome { api.followUser(uid, enabled) }
    override suspend fun roomInfo(roomId: Long) = biliOutcome { api.liveRoomInfo(roomId) }
    override suspend fun hotRoomId() = biliOutcome { api.liveHotRoomId() }
    override suspend fun portraitBackground(roomId: Long) = biliOutcome { api.livePortraitBackground(roomId) }
    override suspend fun qualities(roomId: Long) = biliOutcome { api.liveQualities(roomId) }
    override suspend fun emoticons(roomId: Long) = biliOutcome { api.liveEmoticons(roomId) }
    override suspend fun danmuInfo(roomId: Long) = biliOutcome { api.liveDanmuInfo(roomId) }
    override suspend fun playUrl(roomId: Long, qn: Int, audioOnly: Boolean) =
        biliOutcome { api.livePlayUrl(roomId, qn, audioOnly) }
    override suspend fun superChats(roomId: Long) = biliOutcome { api.liveSuperChats(roomId) }
    override suspend fun like(roomId: Long, anchorId: Long, count: Int) = biliOutcome { api.likeLiveRoom(roomId, anchorId, count) }
    override suspend fun sendDanmaku(roomId: Long, text: String) =
        biliOutcome { api.sendLiveDanmaku(roomId, text) }
}
