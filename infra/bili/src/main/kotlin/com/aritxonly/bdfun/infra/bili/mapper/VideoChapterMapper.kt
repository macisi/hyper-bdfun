package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.video.VideoChapter
import org.json.JSONObject

internal fun normalizeChapterImageUrl(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return when {
        trimmed.startsWith("//") -> "https:$trimmed"
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("http://", ignoreCase = true) -> "https://${trimmed.substring(7)}"
        else -> null
    }
}

internal fun mapVideoChapters(data: JSONObject): List<VideoChapter> {
    val points = data.optJSONArray("view_points") ?: return emptyList()
    if (points.optJSONObject(0)?.optInt("type") != 2) return emptyList()
    return (0 until points.length()).mapNotNull { index ->
        val item = points.optJSONObject(index) ?: return@mapNotNull null
        val from = item.optLong("from", -1)
        val to = item.optLong("to", -1)
        val title = item.optString("content").trim()
        if (from < 0 || to <= from || to > Long.MAX_VALUE / 1000 || title.isEmpty()) return@mapNotNull null
        VideoChapter(title, from * 1000, to * 1000, normalizeChapterImageUrl(item.optString("imgUrl")))
    }
}
