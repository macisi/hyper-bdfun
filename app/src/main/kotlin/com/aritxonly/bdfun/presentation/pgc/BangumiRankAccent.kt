package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.ui.graphics.Color

/** 榜单主题色：按榜名匹配，改榜名也不会掉色。 */
internal fun rankAccent(title: String): Color = when {
    title.contains("热门影视") -> Color(0xFFD81B60)
    title.contains("热门动画") || title.contains("番剧") -> Color(0xFFB3261E)
    title.contains("国创") -> Color(0xFFE65100)
    title.contains("搞笑") -> Color(0xFFFFC107)
    title.contains("喜剧") -> Color(0xFFF9A825)
    title.contains("热血") -> Color(0xFFFF3B30)
    title.contains("动作") -> Color(0xFFEF6C00)
    title.contains("奇幻") -> Color(0xFF34C759)
    title.contains("电影") -> Color(0xFFC62828)
    title.contains("动画") -> Color(0xFF00ACC1)
    title.contains("科幻") -> Color(0xFF3949AB)
    title.contains("惊悚") -> Color(0xFF6A1B9A)
    title.contains("悬疑") -> Color(0xFF1E88E5)
    title.contains("励志") -> Color(0xFFD4A017)
    title.contains("萌系") -> Color(0xFFFF8FAB)
    title.contains("运动") -> Color(0xFF2F80ED)
    title.contains("机战") -> Color(0xFF8E44AD)
    title.contains("小说改编") -> Color(0xFF8D6E63)
    title.contains("漫画改编") -> Color(0xFF26A69A)
    title.contains("原创") -> Color(0xFFFF8A00)
    title.contains("恋爱") -> Color(0xFFFF4F9A)
    title.contains("爱情") -> Color(0xFFFF7A9E)
    title.contains("纪录片") -> Color(0xFF558B2F)
    title.contains("电视剧") -> Color(0xFF1565C0)
    title.contains("综艺") -> Color(0xFFF4511E)
    title.contains("中国大陆") -> Color(0xFFAD1457)
    title.contains("战斗") -> Color(0xFFE64A19)
    title.contains("泡面") -> Color(0xFFF2C94C)
    title.contains("动态漫") -> Color(0xFF4DB6AC)
    else -> Color(0xFF9E9E9E)
}
