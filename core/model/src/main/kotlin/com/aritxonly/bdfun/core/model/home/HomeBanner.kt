package com.aritxonly.bdfun.core.model.home

/** 首页番剧或影视栏目接口返回的一张运营头图。 */
data class HomeBanner(
    val imageUrl: String,
    val coverUrl: String?,
    val title: String,
    val subtitle: String?,
    val link: String?,
)
