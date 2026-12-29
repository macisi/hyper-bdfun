package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.model.library.*
import com.aritxonly.bdfun.core.model.video.VideoItem

data class HistoryDeleteTarget(val kid: Long, val business: String)

interface LibraryRepository {
    suspend fun folders(): Outcome<List<FavoriteFolder>>
    /** 新建收藏夹；[privacy] 为 B 站协议值：0 公开、1 私密，[intro] 为简介。 */
    suspend fun createFolder(title: String, privacy: Int, intro: String = ""): Outcome<FavoriteFolder> =
        Outcome.Failure(AppError.Unknown("不支持新建收藏夹"))
    /** 编辑收藏夹信息；[privacy] 为 B 站协议值：0 公开、1 私密，封面保持为空时由服务端沿用。 */
    suspend fun editFolder(
        folderId: Long,
        title: String,
        intro: String,
        privacy: Int,
        cover: String,
    ): Outcome<FavoriteFolder> = Outcome.Failure(AppError.Unknown("不支持编辑收藏夹"))
    suspend fun deleteFolder(folderId: Long): Outcome<Unit> =
        Outcome.Failure(AppError.Unknown("不支持删除收藏夹"))
    suspend fun collectedFolders(page: Int): Outcome<CollectedFavoritePage> =
        Outcome.Failure(AppError.Unknown("不支持订阅合集"))
    suspend fun seasonVideos(seasonId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>> =
        Outcome.Failure(AppError.Unknown("不支持合集视频列表"))
    suspend fun uncollectFolder(folderId: Long): Outcome<Unit> =
        Outcome.Failure(AppError.Unknown("不支持取消收藏"))
    suspend fun uncollectSeason(seasonId: Long): Outcome<Unit> =
        Outcome.Failure(AppError.Unknown("不支持取消订阅合集"))
    suspend fun videos(folderId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>>
    suspend fun history(max: Long, viewAt: Long, business: String): Outcome<HistoryPage>
    suspend fun enrich(items: List<HistoryItem>): Outcome<List<HistoryItem>>
    suspend fun watchLater(): Outcome<List<HistoryItem>>
    suspend fun removeFavorite(aid: Long, folderId: Long): Outcome<Boolean>
    val favoriteBatchSize: Int get() = 1
    /** 服务端批量删除；返回已确认删除的 aid。 */
    suspend fun removeFavorites(aids: List<Long>, folderId: Long): Outcome<Set<Long>> {
        val removed = mutableSetOf<Long>()
        for (aid in aids) {
            val result = removeFavorite(aid, folderId)
            if (result is Outcome.Success && result.value) removed += aid
        }
        return Outcome.Success(removed)
    }
    suspend fun addFavorite(aid: Long, folderId: Long): Outcome<Boolean>
    suspend fun deleteHistory(aid: Long): Outcome<Boolean>
    suspend fun deleteHistory(aid: Long, business: String): Outcome<Boolean> = deleteHistory(aid)
    val historyBatchSize: Int get() = 1
    val watchLaterBatchSize: Int get() = 1
    suspend fun deleteHistoryBatch(targets: List<HistoryDeleteTarget>): Outcome<Set<HistoryDeleteTarget>> {
        val deleted = mutableSetOf<HistoryDeleteTarget>()
        for (target in targets) {
            val result = deleteHistory(target.kid, target.business)
            if (result is Outcome.Success && result.value) deleted += target
        }
        return Outcome.Success(deleted)
    }
    suspend fun deleteWatchLater(aid: Long): Outcome<Boolean>
    suspend fun deleteWatchLaterBatch(aids: List<Long>): Outcome<Set<Long>> {
        val deleted = mutableSetOf<Long>()
        for (aid in aids) {
            val result = deleteWatchLater(aid)
            if (result is Outcome.Success && result.value) deleted += aid
        }
        return Outcome.Success(deleted)
    }
}
