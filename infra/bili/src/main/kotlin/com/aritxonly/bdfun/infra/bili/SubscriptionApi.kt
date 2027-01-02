package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal suspend fun BiliApiContext.subscriptions(mid: Long, page: Int): Pair<List<FavoriteFolder>, Boolean> =
    withContext(Dispatchers.IO) {
        require(mid > 0 && page > 0)
        val data = dataRequest(
            "/x/v3/fav/folder/collected/list",
            mapOf("up_mid" to mid.toString(), "platform" to "web", "pn" to page.toString(), "ps" to "20"),
        )
        mapSubscriptionFolders(data) to data.optBoolean("has_more")
    }

internal fun mapSubscriptionFolders(data: JSONObject): List<FavoriteFolder> {
    val list = data.optJSONArray("list") ?: return emptyList()
    return (0 until list.length()).mapNotNull { i ->
        val item = list.optJSONObject(i) ?: return@mapNotNull null
        if (item.optInt("type") != 21 || item.optLong("id") <= 0L || item.optString("title") == "该合集已失效") {
            return@mapNotNull null
        }
        FavoriteFolder(
            id = item.getLong("id"),
            title = item.optString("title"),
            count = item.optInt("media_count"),
            cover = biliImage(item.optString("cover"), 360),
        )
    }
}

internal suspend fun BiliApiContext.firstSeasonVideo(id: Long): VideoItem? =
    withContext(Dispatchers.IO) {
        require(id > 0)
        val data = dataRequest(
            "/x/space/fav/season/list",
            mapOf("season_id" to id.toString(), "pn" to "1", "ps" to "1"),
        )
        mapFirstSeasonVideo(data)
    }

internal fun mapFirstSeasonVideo(data: JSONObject): VideoItem? {
    val list = data.optJSONArray("medias") ?: return null
    val info = data.optJSONObject("info")
    val owner = info?.optJSONObject("upper")
    return (0 until list.length()).firstNotNullOfOrNull { i ->
        val item = list.optJSONObject(i) ?: return@firstNotNullOfOrNull null
        val bv = item.optString("bvid").takeIf { it.startsWith("BV") } ?: return@firstNotNullOfOrNull null
        VideoItem(
            bvid = bv,
            aid = item.optLong("id"),
            title = item.optString("title"),
            cover = biliImage(item.optString("cover"), 480),
            ownerName = owner?.optString("name").orEmpty(),
            ownerMid = owner?.optLong("mid") ?: 0L,
            ownerFace = "",
            play = item.optJSONObject("cnt_info")?.optLong("play") ?: 0L,
            danmaku = 0L,
            duration = item.optInt("duration"),
            pubdate = item.optLong("pubtime"),
        )
    }
}
