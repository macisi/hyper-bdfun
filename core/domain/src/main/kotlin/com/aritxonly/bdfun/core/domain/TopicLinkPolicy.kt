package com.aritxonly.bdfun.core.domain

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** 解析出的 B 站话题深链接目标。 */
data class TopicLinkTarget(
    val topicId: Long,
    val topicName: String = "",
)

private val topicSchemePathRegex = Regex("^bilibili://topic/(\\d+)(?=[/?#]|$)", RegexOption.IGNORE_CASE)
private val topicWebHostRegex = Regex(
    "(?:https?://)?(?:(?:www|m)\\.)?bilibili\\.com/(?:topic-detail|v/topic/detail)",
    RegexOption.IGNORE_CASE,
)
private val topicSchemeQueryRegex = Regex("^bilibili://topic/?\\?", RegexOption.IGNORE_CASE)
private val topicBrowserWrapperRegex = Regex("^bilibili://browser/", RegexOption.IGNORE_CASE)
private val topicQueryNameRegex = Regex("(?:[?&]|%3[fF]|%26)topic_name(?:=|%3[dD])([^&#\\s]+)", RegexOption.IGNORE_CASE)

/**
 * 从外部链接或分享文案中解析话题详情页目标。
 * 支持 `m.bilibili.com/topic-detail?topic_id=...`、`www.bilibili.com/v/topic/detail?topic_id=...`、
 * `bilibili://topic/<id>` 及带编码参数的 `bilibili://browser/?url=...`。
 */
fun parseTopicLink(text: String): TopicLinkTarget? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    val pathMatch = topicSchemePathRegex.find(trimmed)
    val id = when {
        pathMatch != null -> pathMatch.groupValues[1].toLongOrNull() ?: 0L
        topicWebHostRegex.containsMatchIn(trimmed) ||
            topicSchemeQueryRegex.containsMatchIn(trimmed) ||
            (topicBrowserWrapperRegex.containsMatchIn(trimmed) && trimmed.contains("topic-detail", ignoreCase = true)) ->
            extractTopicIdFromUrl(trimmed)
        else -> 0L
    }
    if (id <= 0L) return null
    val rawName = topicQueryNameRegex.find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
    val decodedName = if (rawName.isNotBlank()) {
        runCatching { URLDecoder.decode(rawName, StandardCharsets.UTF_8.name()) }.getOrDefault("").trim()
    } else ""
    return TopicLinkTarget(topicId = id, topicName = decodedName)
}
