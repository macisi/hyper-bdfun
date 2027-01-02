package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoTag

private val topicIdParamRegex = Regex("(?:[?&]|%3[fF]|%26)topic_id(?:=|%3[dD])(\\d+)", RegexOption.IGNORE_CASE)

/** 判定是否为可打开「发现音乐」的 BGM 标签。 */
fun VideoTag.isBgmTag(): Boolean = type.equals("bgm", ignoreCase = true) && musicId.isNotBlank()

/** 从 URL 或编码后的跳转链接中提取首个有效的 `topic_id`。 */
fun extractTopicIdFromUrl(url: String): Long = topicIdParamRegex.findAll(url)
    .mapNotNull { it.groupValues.getOrNull(1)?.toLongOrNull() }
    .firstOrNull { it > 0L } ?: 0L

/** 从 `jump_url` 解析真实 `topic_id`（兼容 URL 编码与多参数），缺失时在 `tag_type=topic` 下回退 `id`。 */
fun VideoTag.resolvedTopicId(): Long {
    if (!type.equals("topic", ignoreCase = true)) return 0L
    val fromJump = extractTopicIdFromUrl(jumpUrl)
    return if (fromJump > 0L) fromJump else id.takeIf { it > 0L } ?: 0L
}

/** 判定是否为可跳转「话题详情页」的话题标签。 */
fun VideoTag.isTopicTag(): Boolean = resolvedTopicId() > 0L

/** 标签在胶囊里展示的简洁标题（BGM 先裁剪空白再去掉接口自带的「发现」前缀）。 */
fun VideoTag.displayTitle(): String = when {
    type.equals("bgm", ignoreCase = true) -> {
        val trimmed = name.trim()
        trimmed.removePrefix("发现").trim().ifBlank { trimmed }
    }
    else -> name.trim()
}

/** 解析 `#RRGGBB` 或 `#AARRGGBB` 十六进制颜色为 ARGB Int；非法格式返回 null。 */
fun parseHexColorArgbOrNull(raw: String): Int? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    val parsed = clean.toLongOrNull(16) ?: return null
    return if (clean.length == 6) (0xFF000000L or parsed).toInt() else parsed.toInt()
}
