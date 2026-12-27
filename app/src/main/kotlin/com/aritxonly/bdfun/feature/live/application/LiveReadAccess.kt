package com.aritxonly.bdfun.feature.live.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*

/** 通过Outcome读取直播数据，API与JSON实现均由端口隔离。 */
internal class LiveReadAccess(
    private val repository: LiveRepository, private val login: LoginStatus, private val decoder: LiveMessageDecoder,
) {
    suspend fun viewers(id: Long, uid: Long, daily: Boolean) = repository.viewers(id, uid, daily)
    suspend fun gifts(id: Long) = repository.gifts(id)
    suspend fun history(id: Long) = repository.history(id)
    suspend fun recommendations() = repository.recommendations()
    suspend fun relation(uid: Long) = repository.relation(uid)
    suspend fun follow(uid: Long, enabled: Boolean) = repository.follow(uid, enabled)
    val isLoggedIn get() = login.isLoggedIn()
    suspend fun liveRoomInfo(id: Long) = repository.roomInfo(id)
    suspend fun liveHotRoomId() = repository.hotRoomId()
    suspend fun livePortraitBackground(id: Long) = repository.portraitBackground(id)
    suspend fun liveQualities(id: Long) = repository.qualities(id)
    suspend fun liveEmoticons(id: Long) = repository.emoticons(id)
    suspend fun liveDanmuInfo(id: Long) = repository.danmuInfo(id)
    suspend fun livePlayUrl(id: Long, qn: Int, audioOnly: Boolean = false) = repository.playUrl(id, qn, audioOnly)
    suspend fun superChats(id: Long) = repository.superChats(id)
    suspend fun like(id: Long, anchorId: Long, count: Int) = repository.like(id, anchorId, count)
    suspend fun sendDanmaku(id: Long, text: String) = repository.sendDanmaku(id, text)
    fun decode(raw: String, id: Long) = decoder.decode(raw, id)
}
