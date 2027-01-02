package com.aritxonly.bdfun.core.model.library

data class FavoriteFolder(
    val id: Long,
    val title: String,
    val count: Int,
    val cover: String,
    val intro: String = "",
    /** B 站收藏夹属性位：bit0 为私密标记，bit1 置位表示自建收藏夹；旧响应缺省时不做默认夹拦截。 */
    val attr: Int? = null,
    /** 接口原始封面地址；编辑收藏夹时要原样回传，不能用展示用的缩放地址覆盖。 */
    val sourceCover: String = "",
    val canDelete: Boolean = id > 0L && attr != null && (attr and 2) != 0,
) {
    val isPublic: Boolean? get() = attr?.let { (it and 1) == 0 }
    val isDefault: Boolean get() = attr?.let { (it and 2) == 0 } ?: false
}
