package com.aritxonly.bdfun.core.domain

data class ParsedShareTargets(
    val url: String?,
    val bvid: String?,
)

private val SHARE_URL_REGEX = Regex("https?://[^\\s]+")
private val SHARE_BVID_REGEX = Regex("BV[0-9A-Za-z]{10}")
private const val TRAILING_URL_PUNCTUATION = ".,;:!?)\\]》」』】、。，！？；：'\""

/**
 * 从分享文案中提取干净的 HTTP/HTTPS 链接与 BV 号，供系统分享面板顶部快捷动作使用。
 */
fun parseShareTargets(text: String): ParsedShareTargets {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ParsedShareTargets(url = null, bvid = null)
    val rawUrl = SHARE_URL_REGEX.find(trimmed)?.value
    val url = rawUrl
        ?.trimEnd { it in TRAILING_URL_PUNCTUATION }
        ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    val bvid = SHARE_BVID_REGEX.find(trimmed)?.value
    return ParsedShareTargets(url = url, bvid = bvid)
}
