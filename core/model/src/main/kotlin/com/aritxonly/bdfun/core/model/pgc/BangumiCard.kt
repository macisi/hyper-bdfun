package com.aritxonly.bdfun.core.model.pgc

/** 番剧附加元信息：首播时间、地区、风格、更新时间。 */
data class BangumiMeta(
    val premiere: String = "",
    val areas: String = "",
    val styles: String = "",
    val renewalTime: String = "",
)

/** 番剧页卡片：最近追番与推荐共用。 */
data class BangumiCard(
    val seasonId: Long,
    val title: String,
    val cover: String,
    /** 集数文案，例如「全12话」「更新至第8话」，显示在视频卡片的 UP 主位置。 */
    val indexShow: String = "",
    /** 追番数文案，例如「1234.5万追番」，显示在视频卡片的播放量位置。 */
    val followText: String = "",
    /** 需要大会员：封面右上角角标。 */
    val vip: Boolean = false,
    /** 接口 badge 文案，例如「独家」；大会员角标走 [vip]，这里不再重复显示「大会员」。 */
    val badge: String = "",
    /** 一句话简介（番剧详情 subtitle/evaluate），头图副标题用；列表卡片不显示。 */
    val subtitle: String = "",
    /** 观看进度文案（来自追番/追剧列表），例如「看到第5话 12:34」。 */
    val progress: String = "",
    /** 追番状态：0 全部、1 想看、2 在看、3 看过。 */
    val followStatus: Int = 0,
    val meta: BangumiMeta = BangumiMeta(),
) {
    val premiere: String get() = meta.premiere
    val areas: String get() = meta.areas
    val styles: String get() = meta.styles
    val renewalTime: String get() = meta.renewalTime
}
