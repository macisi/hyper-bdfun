package com.aritxonly.bdfun.infra.bili

import java.security.MessageDigest

internal const val BILI_API = "https://api.bilibili.com"
internal const val BILI_APP_API = "https://app.bilibili.com"
internal const val BILI_APP_UA =
    "Mozilla/5.0 BiliDroid/8.43.0 (bbcallen@gmail.com) os/android model/android " +
        "mobi_app/android build/8430300 channel/master innerVer/8430300 osVer/15 network/2"
internal const val BILI_APP = "https://app.bilibili.com"

/**
 * App 推荐用的 HD 端 UA / trace-id / statistics。
 *
 * 与 PiliPlus 的 `rcmdVideoListApp` 完全一致：`app-key: android_hd` + `mobi_app: android_i`
 * + 这份 2.0.1 HD UA。
 */
internal const val BILI_APP_HD_UA =
    "Mozilla/5.0 BiliDroid/2.0.1 (bbcallen@gmail.com) os/android model/android_hd " +
        "mobi_app/android_hd build/2001100 channel/master innerVer/2001100 osVer/15 network/2"
internal const val BILI_APP_TRACE_ID =
    "11111111111111111111111111111111:1111111111111111:0:0"
internal const val BILI_APP_STATISTICS =
    """{"appId":1,"platform":3,"version":"8.43.0","abtest":""}"""
/** Android App 的 appkey / appsec，用于 app.bilibili.com 的签名。 */
internal const val BILI_APP_KEY = "dfca71928277209b"
internal const val BILI_APP_SEC = "b5475a8825547a4fc26c7d518eaaa02e"
/** TV 端 appkey，用于 /x/passport-tv-login 扫码换 access_key。 */
internal const val BILI_TV_APP_KEY = "4409e2ce8ffd12b8"
internal const val BILI_TV_APP_SEC = "59b43e04ad6965f34319062b478f83dd"
internal val BILI_APP_HEADERS = mapOf(
    "env" to "prod",
    "app-key" to "android64",
    "x-bili-aurora-zone" to "sh001",
)
internal const val BILI_PASSPORT = "https://passport.bilibili.com"
internal const val BILI_VC = "https://api.vc.bilibili.com"
const val BILI_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

private const val HEX_DIGITS = "0123456789ABCDEF"

internal fun encodeBiliParameter(value: String): String = buildString(value.length) {
    for (byte in value.toByteArray(Charsets.UTF_8)) {
        val code = byte.toInt() and 0xFF
        val ch = code.toChar()
        if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' ||
            ch == '-' || ch == '_' || ch == '.' || ch == '~'
        ) {
            append(ch)
        } else {
            append('%')
            append(HEX_DIGITS[code ushr 4])
            append(HEX_DIGITS[code and 0x0F])
        }
    }
}

internal fun biliMd5(value: String): String {
    val digest = MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
    return hex(digest)
}

internal fun biliImage(url: String, width: Int = 0): String =
    com.aritxonly.bdfun.core.common.biliImageUrl(url, width)

internal fun biliAvatar(url: String, size: Int): String {
    val result = com.aritxonly.bdfun.core.common.normalizeHttpsUrl(url)
    if (result.isEmpty()) return ""
    return if (!result.contains("@")) "$result@${size}w_${size}h_1c.webp" else result
}

private val HtmlTagPattern = Regex("<[^>]+>")
private val HtmlEntityPattern = Regex("&(#\\d+|#x[0-9a-fA-F]+|[a-zA-Z]+);")

internal fun cleanBiliHtml(text: String): String {
    if (text.isBlank()) return ""
    val stripped = text.replace(HtmlTagPattern, "")
    return HtmlEntityPattern.replace(stripped) { match ->
        when (val token = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> when {
                token.startsWith("#x", ignoreCase = true) ->
                    token.drop(2).toIntOrNull(16)?.takeIf(Character::isValidCodePoint)
                        ?.let { String(Character.toChars(it)) } ?: match.value
                token.startsWith("#") ->
                    token.drop(1).toIntOrNull(10)?.takeIf(Character::isValidCodePoint)
                        ?.let { String(Character.toChars(it)) } ?: match.value
                else -> match.value
            }
        }
    }
}

/** App 推荐可能只给 aid，AV/BV 换算覆盖 51 位稿件号。 */
internal fun biliAidToBvid(aid: Long): String =
    com.aritxonly.bdfun.core.common.biliAidToBvid(aid)

/** 动态接口的播放量/弹幕数有时是「14.6万」「1.2亿」这种文字，不能直接 toLong。 */
internal fun parseBiliCountText(text: String): Long {
    val raw = text.trim()
    if (raw.isBlank() || raw == "-" || raw == "--") return 0L
    val multiplier = when {
        raw.endsWith("亿") -> 100_000_000.0
        raw.endsWith("万") -> 10_000.0
        else -> 1.0
    }
    val number = raw.removeSuffix("亿").removeSuffix("万").toDoubleOrNull() ?: return 0L
    return (number * multiplier).toLong()
}

internal fun parseBiliDurationText(text: String): Int {
    if (text.isBlank() || text == "0") return 0
    return runCatching {
        val parts = text.split(":")
        when (parts.size) {
            3 -> parts[0].toInt() * 3600 + parts[1].toInt() * 60 + parts[2].toInt()
            2 -> parts[0].toInt() * 60 + parts[1].toInt()
            else -> text.toIntOrNull() ?: 0
        }
    }.getOrDefault(0)
}

internal fun biliQualityLabel(id: Int): String =
    com.aritxonly.bdfun.core.domain.standardVideoQualityLabel(id)
