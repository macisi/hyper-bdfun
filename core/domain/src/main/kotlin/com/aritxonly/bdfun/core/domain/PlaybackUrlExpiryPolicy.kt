package com.aritxonly.bdfun.core.domain

const val PLAYBACK_URL_EXPIRY_LEAD_SEC = 60L

private val DeadlineParamPattern = Regex("(?:[?&]|&amp;)deadline=(\\d+)")

/** 提取 B 站播放地址（含 MPD XML 中转义后的 BaseURL）中的 `deadline` 秒级时间戳。 */
fun extractPlaybackUrlDeadlines(url: String): List<Long> =
    DeadlineParamPattern.findAll(url)
        .mapNotNull { it.groupValues.getOrNull(1)?.toLongOrNull() }
        .toList()

fun isPlaybackUrlExpired(
    url: String?,
    nowEpochSec: Long,
    leadSec: Long = PLAYBACK_URL_EXPIRY_LEAD_SEC,
): Boolean {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty() || raw.startsWith("file://", ignoreCase = true)) return false
    val deadlines = extractPlaybackUrlDeadlines(raw)
    if (deadlines.isEmpty()) return false
    val threshold = nowEpochSec + leadSec.coerceAtLeast(0L)
    return deadlines.any { it <= threshold }
}

fun isAnyPlaybackUrlExpired(
    urls: Iterable<String?>,
    nowEpochSec: Long,
    leadSec: Long = PLAYBACK_URL_EXPIRY_LEAD_SEC,
): Boolean = urls.any { isPlaybackUrlExpired(it, nowEpochSec, leadSec) }
