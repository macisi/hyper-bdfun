package com.aritxonly.bdfun.core.model.library

enum class CollectedFavoriteKind {
    /** 收藏的他人的收藏夹（type = 11），视频列表走 /x/v3/fav/resource/list。 */
    CollectedFolder,
    /** 订阅的他人 UGC 合集（type = 21），视频列表走 /x/space/fav/season/list。 */
    UgcSeason,
}

data class CollectedFavoriteItem(
    val id: Long,
    val fid: Long,
    val title: String,
    val cover: String,
    val intro: String,
    val count: Int,
    val type: Int,
    val kind: CollectedFavoriteKind,
    val upperName: String = "",
    val upperMid: Long = 0L,
    val upperFace: String = "",
)

data class CollectedFavoritePage(
    val items: List<CollectedFavoriteItem>,
    val hasMore: Boolean,
    val total: Int,
)
