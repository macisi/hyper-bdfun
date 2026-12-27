package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.mapper.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private suspend fun BiliApiContext.liveData(roomId: Long, path: String, params: Map<String, String>) =
    dataRequest("/xlive/$path", params, base = "https://api.live.bilibili.com", referer = "https://live.bilibili.com/$roomId")

internal suspend fun BiliApiContext.liveViewers(roomId: Long, uid: Long, daily: Boolean) = withContext(Dispatchers.IO) {
    val path = if (daily) "queryContributionRank" else "getOnlineGoldRank"
    val params = mapOf("ruid" to uid.toString(), "page" to "1") + if (daily) {
        mapOf("room_id" to roomId.toString(), "page_size" to "50", "type" to "daily_rank",
            "switch" to "today_rank", "platform" to "web", "web_location" to "444.8")
    } else mapOf("roomId" to roomId.toString(), "pageSize" to "50")
    mapLiveAudience(liveData(roomId, "general-interface/v1/rank/$path", params))
}

internal suspend fun BiliApiContext.liveHistory(roomId: Long) = withContext(Dispatchers.IO) {
    mapLiveHistory(liveData(roomId, "web-room/v1/dM/gethistory", mapOf("roomid" to roomId.toString())))
}

internal suspend fun BiliApiContext.liveGifts(roomId: Long) = withContext(Dispatchers.IO) {
    mapLiveGifts(liveData(roomId, "web-room/v1/giftPanel/roomGiftList",
        mapOf("room_id" to roomId.toString(), "platform" to "pc")))
}
