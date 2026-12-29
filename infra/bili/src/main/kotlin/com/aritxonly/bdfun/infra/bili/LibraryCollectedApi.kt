package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.library.CollectedFavoritePage
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.infra.bili.mapper.mapCollectedFavoritesPage
import com.aritxonly.bdfun.infra.bili.mapper.mapSeasonFavoriteVideos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 订阅的他人合集（type=21）与收藏的他人收藏夹（type=11）；
 * 与 created/list-all 严格分开，避免写操作弹窗误把只读订阅夹当成自建目标。
 */
internal suspend fun BiliApiContext.collectedFavoriteFolders(page: Int, pageSize: Int = 20): CollectedFavoritePage =
    withContext(Dispatchers.IO) {
        if (!isLoggedIn || mid <= 0L) return@withContext CollectedFavoritePage(emptyList(), false, 0)
        val data = dataRequest(
            "/x/v3/fav/folder/collected/list",
            mapOf(
                "up_mid" to mid.toString(),
                "pn" to page.coerceAtLeast(1).toString(),
                "ps" to pageSize.toString(),
                "platform" to "web",
            ),
        )
        mapCollectedFavoritesPage(data)
    }

internal suspend fun BiliApiContext.favoriteSeasonVideos(
    seasonId: Long,
    page: Int,
    pageSize: Int = 20,
): Pair<List<VideoItem>, Boolean> = withContext(Dispatchers.IO) {
    val safePage = page.coerceAtLeast(1)
    val data = dataRequest(
        "/x/space/fav/season/list",
        mapOf(
            "season_id" to seasonId.toString(),
            "pn" to safePage.toString(),
            "ps" to pageSize.toString(),
            "platform" to "web",
        ),
    )
    mapSeasonFavoriteVideos(data, safePage, pageSize).also { (videos, _) ->
        prefetchVideoDimensions(videos)
    }
}

internal suspend fun BiliApiContext.uncollectFavoriteFolder(folderId: Long) = withContext(Dispatchers.IO) {
    postRequest(
        "/x/v3/fav/folder/unfav",
        mapOf(
            "media_id" to folderId.toString(),
            "platform" to "web",
            "csrf" to csrf,
        ),
    )
    Unit
}
