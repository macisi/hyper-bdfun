package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoDetail

data class AuthorRelation(val followed: Boolean = false, val mutual: Boolean = false)
data class StaffRelationToken(val detailRevision: Long, val members: Map<Long, Long>)
data class VideoRelations(
    val author: AuthorRelation = AuthorRelation(),
    val members: Map<Long, AuthorRelation> = emptyMap(),
)

data class VideoInteractionState(
    val detail: VideoDetail? = null,
    val liked: Boolean = false, val disliked: Boolean = false, val likeCount: Long = 0,
    val coined: Boolean = false, val coinCount: Long = 0,
    val favorited: Boolean = false, val favoriteCount: Long = 0, val shareCount: Long = 0,
    val relations: VideoRelations = VideoRelations(),
    val favorites: VideoFavoriteState = VideoFavoriteState(), val busy: Boolean = false,
) {
    val relation get() = relations.author
    val memberRelations get() = relations.members
    val followed get() = relations.author.followed
    val mutual get() = relations.author.mutual
    val season get() = favorites.season
    val seasonFav get() = season.selected
    val seasonFavBusy get() = season.busy
    val folders get() = favorites.folders
    val folderIds get() = favorites.folderIds
    val favoritesLoading get() = favorites.favoritesLoading
    val favoritesLoaded get() = favorites.favoritesLoaded
    val pendingFolder get() = favorites.pendingFolder
    val creatingFolder get() = favorites.creatingFolder
    val savingFolders get() = favorites.savingFolders
    val lastCreatedFolderId get() = favorites.lastCreatedFolderId
}

data class SeasonFavoriteState(val selected: Boolean? = null, val busy: Boolean = false)

data class VideoFavoriteState(
    val folders: List<FavoriteFolder> = emptyList(), val folderIds: Set<Long> = emptySet(),
    val favoritesLoading: Boolean = false, val favoritesLoaded: Boolean = false,
    val pendingFolder: Long? = null,
    val creatingFolder: Boolean = false, val savingFolders: Boolean = false,
    val lastCreatedFolderId: Long? = null,
    val season: SeasonFavoriteState = SeasonFavoriteState(),
)
