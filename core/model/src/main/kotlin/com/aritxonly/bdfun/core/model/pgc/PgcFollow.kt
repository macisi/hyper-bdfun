package com.aritxonly.bdfun.core.model.pgc

enum class PgcFollowType(val apiValue: Int, val label: String) {
    Bangumi(1, "追番"),
    Cinema(2, "追剧"),
}

enum class PgcFollowStatus(val apiValue: Int, val label: String) {
    All(0, "全部"),
    Watching(2, "在看"),
    Want(1, "想看"),
    Watched(3, "看过"),
}

data class PgcFollowPage(
    val items: List<BangumiCard>,
    val total: Int,
    val page: Int,
    val pageSize: Int,
    val hasMore: Boolean,
)
