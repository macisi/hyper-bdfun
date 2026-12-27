package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.live.*

/** 保留main的空房间/未开播回退；传输错误由Outcome承载。 */
interface LiveRepository {
    suspend fun viewers(roomId: Long, uid: Long, daily: Boolean): Outcome<LiveAudience>
    suspend fun gifts(roomId: Long): Outcome<List<LiveGift>>
    suspend fun history(roomId: Long): Outcome<List<LiveChatMessage>>
    suspend fun recommendations(): Outcome<List<LiveCard>>
    suspend fun relation(uid: Long): Outcome<Int?>
    suspend fun follow(uid: Long, enabled: Boolean): Outcome<Boolean>
    suspend fun roomInfo(roomId: Long): Outcome<LiveRoomInfo?>
    suspend fun hotRoomId(): Outcome<Long?>
    suspend fun portraitBackground(roomId: Long): Outcome<String?>
    suspend fun qualities(roomId: Long): Outcome<List<Pair<Int, String>>>
    suspend fun emoticons(roomId: Long): Outcome<Map<String, String>>
    suspend fun danmuInfo(roomId: Long): Outcome<Pair<String, List<String>>?>
    suspend fun playUrl(roomId: Long, qn: Int, audioOnly: Boolean = false): Outcome<LiveStream?>
    suspend fun superChats(roomId: Long): Outcome<List<com.aritxonly.bdfun.core.model.live.LiveChatMessage>>
    suspend fun like(roomId: Long, anchorId: Long, count: Int): Outcome<Unit>
    suspend fun sendDanmaku(roomId: Long, text: String): Outcome<Unit>
}
