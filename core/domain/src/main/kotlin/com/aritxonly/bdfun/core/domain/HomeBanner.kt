package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.home.HomeBanner
import com.aritxonly.bdfun.core.model.home.HomeChannel

fun pgcBannerPageName(channel: HomeChannel): String? = when (channel) {
    HomeChannel.Bangumi -> "bangumi_tab"
    HomeChannel.Cinema -> "cinema_tab"
    else -> null
}

/** 图片和标题的空值回退规则集中在领域层，供不同数据来源复用。 */
fun homeBanner(image: String, cover: String, title: String, subtitle: String, link: String): HomeBanner? {
    val coverUrl = cover.trim().takeIf { it.isNotEmpty() }
    val imageUrl = image.trim().ifEmpty { coverUrl.orEmpty() }.takeIf { it.isNotEmpty() } ?: return null
    val sub = subtitle.trim().takeIf { it.isNotEmpty() }
    return HomeBanner(imageUrl, coverUrl, title.trim().ifEmpty { sub ?: "精彩推荐" }, sub, link.trim().takeIf { it.isNotEmpty() })
}
