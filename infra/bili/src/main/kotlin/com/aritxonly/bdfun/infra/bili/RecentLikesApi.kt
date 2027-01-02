package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal suspend fun BiliApiContext.recentLikes(mid: Long, page: Int): List<VideoItem> =
    withContext(Dispatchers.IO) {
        require(mid > 0 && page > 0)
        // 仅带网页 Cookie 时接口也能返回 code=0，但可能把自己的点赞列表当作访客数据。
        val params = mutableMapOf(
            "vmid" to mid.toString(),
            "pn" to page.toString(),
            "ps" to "20",
            "build" to "9170300",
            "mobi_app" to "android",
            "platform" to "android",
        )
        signAppParams(params)
        val data = dataRequest(
            "/x/v2/space/likearc",
            params,
            base = BILI_APP,
            userAgent = BILI_APP_UA,
            headers = BILI_APP_HEADERS,
        )
        mapRecentLikes(data)
    }

internal fun mapRecentLikes(data: JSONObject): List<VideoItem> {
    val items = data.optJSONArray("item") ?: run {
        check(data.optInt("count", -1) == 0) { "Missing like archive items" }
        return emptyList()
    }
    return (0 until items.length()).mapNotNull { i ->
        val item = items.optJSONObject(i) ?: return@mapNotNull null
        val param = item.optString("param")
        val aid = param.toLongOrNull() ?: item.optLong("aid")
        val bvid = item.optString("bvid").takeIf { it.startsWith("BV") }
            ?: param.takeIf { it.startsWith("BV") }
            ?: biliAidToBvid(aid)
        if (bvid.isBlank()) return@mapNotNull null
        VideoItem(
            bvid = bvid,
            aid = aid,
            title = item.optString("title"),
            cover = biliImage(item.optString("cover"), 480),
            ownerName = item.optString("author"),
            ownerMid = item.optLong("mid"),
            ownerFace = "",
            play = item.optLong("play"),
            danmaku = 0L,
            duration = item.optInt("duration"),
            pubdate = item.optLong("ctime"),
        )
    }.also { check(it.isNotEmpty() || items.length() == 0) { "Invalid like archive items" } }
}
