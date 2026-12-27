package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.LiveRepository

class BiliLiveRepository(private val backend: BiliBackend) : LiveRepository {
    override suspend fun viewers(roomId: Long, uid: Long, daily: Boolean) =
        biliOutcome { backend.api.liveViewers(roomId, uid, daily) }
    override suspend fun gifts(roomId: Long) = biliOutcome { backend.api.liveGifts(roomId) }
    override suspend fun history(roomId: Long) = biliOutcome { backend.api.liveHistory(roomId) }
    override suspend fun recommendations() = biliOutcome { backend.liveRecommend() }
    override suspend fun relation(uid: Long) = biliOutcome { backend.relation(uid) }
    override suspend fun follow(uid: Long, enabled: Boolean) = biliOutcome { backend.followUser(uid, enabled) }
    override suspend fun roomInfo(roomId: Long) = biliOutcome { backend.liveRoomInfo(roomId) }
    override suspend fun hotRoomId() = biliOutcome { backend.liveHotRoomId() }
    override suspend fun portraitBackground(roomId: Long) = biliOutcome { backend.livePortraitBackground(roomId) }
    override suspend fun qualities(roomId: Long) = biliOutcome { backend.liveQualities(roomId) }
    override suspend fun emoticons(roomId: Long) = biliOutcome { backend.liveEmoticons(roomId) }
    override suspend fun danmuInfo(roomId: Long) = biliOutcome { backend.liveDanmuInfo(roomId) }
    override suspend fun playUrl(roomId: Long, qn: Int, audioOnly: Boolean) =
        biliOutcome { backend.livePlayUrl(roomId, qn, audioOnly) }
    override suspend fun superChats(roomId: Long) = biliOutcome { backend.api.liveSuperChats(roomId) }
    override suspend fun like(roomId: Long, anchorId: Long, count: Int) = biliOutcome { backend.api.likeLiveRoom(roomId, anchorId, count) }
    override suspend fun sendDanmaku(roomId: Long, text: String) =
        biliOutcome { backend.sendLiveDanmaku(roomId, text) }
}
