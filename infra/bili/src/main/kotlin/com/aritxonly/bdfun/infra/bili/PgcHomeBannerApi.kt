package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.homeBanner
import com.aritxonly.bdfun.core.domain.pgcBannerPageName
import com.aritxonly.bdfun.core.model.home.HomeBanner
import com.aritxonly.bdfun.core.model.home.HomeChannel
import org.json.JSONObject

internal suspend fun BiliBackend.pgcHomeBanners(channel: HomeChannel): List<HomeBanner> {
    val page = requireNotNull(pgcBannerPageName(channel))
    val root = api.rawRequest("/pgc/page/channel", mapOf("page_name" to page), referer = "https://www.bilibili.com/")
    return mapPgcHomeBanners(root)
}

internal fun mapPgcHomeBanners(root: JSONObject): List<HomeBanner> {
    val code = root.optInt("code", -1)
    if (code != 0) throw BiliException(code, root.optString("message").ifBlank { "请求失败（$code）" })
    val modules = root.optJSONObject("data")?.optJSONArray("modules") ?: return emptyList()
    val banner = (0 until modules.length()).asSequence().mapNotNull { modules.optJSONObject(it) }
        .firstOrNull { it.optString("type") == "BANNER" } ?: return emptyList()
    val items = banner.optJSONObject("module_data")?.optJSONArray("items") ?: return emptyList()
    return (0 until items.length()).mapNotNull { index ->
        val item = items.optJSONObject(index) ?: return@mapNotNull null
        fun value(name: String) = if (item.isNull(name)) "" else item.optString(name)
        homeBanner(value("bg_img"), value("cover"), value("title"), value("sub_title"), value("url"))
    }
}
