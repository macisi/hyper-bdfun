package com.aritxonly.bdfun.core.domain

enum class FavoriteFolderTitleError { Empty, TooLong }

/** 新建收藏夹的名称规则：去掉首尾空白，B 站限制 20 个字。 */
object FavoriteFolderTitlePolicy {
    const val MAX_LENGTH = 20

    fun normalize(raw: String): String = raw.trim()

    fun validate(raw: String): FavoriteFolderTitleError? {
        val title = normalize(raw)
        return when {
            title.isEmpty() -> FavoriteFolderTitleError.Empty
            title.length > MAX_LENGTH -> FavoriteFolderTitleError.TooLong
            else -> null
        }
    }
}
