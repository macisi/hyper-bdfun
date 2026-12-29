package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.library.CollectedFavoriteItem
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteKind
import com.aritxonly.bdfun.core.model.library.CollectedFavoritePage
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import com.aritxonly.bdfun.infra.bili.biliImage as image
import org.json.JSONObject

internal fun mapCollectedFavoritesPage(data: JSONObject): CollectedFavoritePage {
    val total = data.optInt("count", 0)
    val hasMore = data.optBoolean("has_more", false)
    val items = data.optJSONArray("list").objects().mapNotNull { obj ->
        val id = obj.l("id")
        if (id <= 0L) return@mapNotNull null
        val type = obj.optInt("type", 11)
        val upper = obj.optJSONObject("upper")
        val kind = if (type == 21) CollectedFavoriteKind.UgcSeason else CollectedFavoriteKind.CollectedFolder
        CollectedFavoriteItem(
            id = id,
            fid = obj.l("fid"),
            title = obj.s("title"),
            cover = image(obj.s("cover"), 360),
            intro = obj.s("intro"),
            count = obj.optInt("media_count", 0),
            type = type,
            kind = kind,
            upperName = upper?.s("name").orEmpty(),
            upperMid = upper?.l("mid") ?: 0L,
            upperFace = avatar(upper?.s("face").orEmpty(), 120),
        )
    }
    return CollectedFavoritePage(items = items, hasMore = hasMore, total = total)
}

internal fun mapSeasonFavoriteVideos(data: JSONObject, page: Int, pageSize: Int): Pair<List<VideoItem>, Boolean> {
    val (videos, _) = mapFavoriteVideos(data)
    val infoCount = data.optJSONObject("info")?.optInt("media_count", 0) ?: 0
    val explicitHasMore = if (data.has("has_more")) data.optBoolean("has_more", false) else null
    val hasMore = explicitHasMore ?: (videos.isNotEmpty() && (page * pageSize < infoCount || (infoCount == 0 && videos.size >= pageSize)))
    return videos to hasMore
}
