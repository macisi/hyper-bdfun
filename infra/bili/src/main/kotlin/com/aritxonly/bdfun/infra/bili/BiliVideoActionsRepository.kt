package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.VideoActionsRepository

internal class BiliVideoActionsRepository(private val api: BiliApiContext) : VideoActionsRepository {
    override suspend fun seasonFavorite(bvid: String) = biliOutcome { api.seasonFavorite(bvid) }
    override suspend fun setSeasonFavorite(seasonId: Long, enabled: Boolean) = biliOutcome { api.setSeasonFavorite(seasonId, enabled) }
    override suspend fun like(aid: Long, enabled: Boolean) = biliOutcome { api.likeVideo(aid, enabled); Unit }
    override suspend fun dislike(aid: Long, enabled: Boolean) = biliOutcome { api.dislikeVideo(aid, enabled); Unit }
    override suspend fun coin(aid: Long, count: Int, alsoLike: Boolean) =
        biliOutcome { api.coinVideo(aid, count, alsoLike); Unit }
    override suspend fun follow(mid: Long, enabled: Boolean) = biliOutcome { api.followUser(mid, enabled); Unit }
    override suspend fun watchLater(aid: Long) = biliOutcome { api.addWatchLater(aid) }
    override suspend fun folders() = biliOutcome { api.favoriteFolders() }
    override suspend fun createFolder(title: String, privacy: Int) =
        biliOutcome { api.createFavoriteFolder(title, privacy) }
    override suspend fun folderIds(aid: Long) = biliOutcome { api.favoriteFolderIds(aid) }
    override suspend fun setFavorite(aid: Long, folderId: Long, enabled: Boolean) =
        biliOutcome { api.setFavorite(aid, folderId, enabled) }
    override suspend fun removeFavorites(aid: Long, folderIds: Set<Long>) =
        biliOutcome { api.removeFavoriteAll(aid, folderIds); Unit }
}
