package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.LibraryRepository
import com.aritxonly.bdfun.core.domain.HistoryDeleteTarget
import com.aritxonly.bdfun.core.model.library.HistoryItem

internal class BiliLibraryRepository(private val api: BiliApiContext) : LibraryRepository {
    override val favoriteBatchSize = 20
    override val historyBatchSize = 20
    override val watchLaterBatchSize = 20
    override suspend fun folders() = biliOutcome { api.favoriteFolders() }
    override suspend fun createFolder(title: String, privacy: Int, intro: String) =
        biliOutcome { api.createFavoriteFolder(title, privacy, intro) }
    override suspend fun editFolder(
        folderId: Long,
        title: String,
        intro: String,
        privacy: Int,
        cover: String,
    ) = biliOutcome { api.editFavoriteFolder(folderId, title, intro, privacy, cover) }
    override suspend fun deleteFolder(folderId: Long) = biliOutcome { api.deleteFavoriteFolder(folderId) }
    override suspend fun collectedFolders(page: Int) = biliOutcome { api.collectedFavoriteFolders(page) }
    override suspend fun seasonVideos(seasonId: Long, page: Int) = biliOutcome { api.favoriteSeasonVideos(seasonId, page) }
    override suspend fun uncollectFolder(folderId: Long) = biliOutcome { api.uncollectFavoriteFolder(folderId) }
    override suspend fun uncollectSeason(seasonId: Long) = biliOutcome { api.setSeasonFavorite(seasonId, false) }
    override suspend fun videos(folderId: Long, page: Int) = biliOutcome { api.favoriteVideosPage(folderId, page) }
    override suspend fun history(max: Long, viewAt: Long, business: String) = biliOutcome { api.historyPage(max, viewAt, business) }
    override suspend fun enrich(items: List<HistoryItem>) = biliOutcome { api.enrichHistoryStats(items) }
    override suspend fun watchLater() = biliOutcome { api.watchLater() }
    override suspend fun removeFavorite(aid: Long, folderId: Long) = biliOutcome { api.removeFavoriteAll(aid, listOf(folderId)) }
    override suspend fun removeFavorites(aids: List<Long>, folderId: Long) = biliOutcome { api.removeFavoriteBatch(aids, folderId) }
    override suspend fun addFavorite(aid: Long, folderId: Long) = biliOutcome { api.setFavorite(aid, folderId, true) }
    override suspend fun deleteHistory(aid: Long) = biliOutcome { api.deleteHistory(aid) }
    override suspend fun deleteHistory(aid: Long, business: String) = biliOutcome { api.deleteHistory(aid, business) }
    override suspend fun deleteHistoryBatch(targets: List<HistoryDeleteTarget>) = biliOutcome { api.deleteHistoryBatch(targets) }
    override suspend fun deleteWatchLaterBatch(aids: List<Long>) = biliOutcome { api.deleteWatchLaterBatch(aids) }
    override suspend fun deleteWatchLater(aid: Long) = biliOutcome { api.deleteWatchLater(aid) }
}
