package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.library.FavoriteFolder

/** 收藏夹简介规则：去掉首尾空白，最多 200 字（与 B 站 Web 端一致）。 */
object FavoriteFolderIntroPolicy {
    const val MAX_LENGTH = 200
    fun normalize(raw: String): String = raw.trim().take(MAX_LENGTH)
}

/**
 * 解析「视频」默认视图应展示的收藏夹索引：
 * 优先取第一个 [FavoriteFolder.isDefault] == true 的收藏夹；
 * 若服务端缺省 attr 导致无显式默认夹，则兜底返回 0；空列表返回 -1。
 */
fun resolveDefaultFavoriteFolderIndex(folders: List<FavoriteFolder>): Int {
    if (folders.isEmpty()) return -1
    val explicit = folders.indexOfFirst { it.isDefault }
    return if (explicit >= 0) explicit else 0
}
