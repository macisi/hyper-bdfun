package com.aritxonly.bdfun.core.domain

import kotlin.math.roundToInt

val LOCAL_VIDEO_SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

const val LOCAL_VIDEO_BOOST_SPEED = 2.0f

enum class LocalVideoResizeMode(val label: String) {
    Fit("适应"),
    Fill("填充"),
    Zoom("裁剪"),
    ;

    fun next(): LocalVideoResizeMode = entries[(ordinal + 1) % entries.size]
}

fun resolveLocalVideoTitle(displayName: String?, uriString: String?): String {
    val named = displayName?.trim().orEmpty()
    if (named.isNotEmpty()) return named
    val raw = uriString?.trim().orEmpty()
    if (raw.isEmpty()) return "本地视频"
    val withoutQuery = raw.substringBefore('?').substringBefore('#')
    val segment = withoutQuery.substringAfterLast('/', "").trim()
    val decoded = decodePercentUtf8(segment).trim()
    return decoded.ifEmpty { "本地视频" }
}

private fun decodePercentUtf8(input: String): String {
    if ('%' !in input) return input
    val bytes = ArrayList<Byte>(input.length)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        if (ch == '%' && i + 2 < input.length) {
            val hi = input[i + 1].digitToIntOrNull(16)
            val lo = input[i + 2].digitToIntOrNull(16)
            if (hi != null && lo != null) {
                bytes.add(((hi shl 4) or lo).toByte())
                i += 3
                continue
            }
        }
        for (b in ch.toString().encodeToByteArray()) bytes.add(b)
        i++
    }
    return bytes.toByteArray().decodeToString()
}

fun resolveSubtitleMimeType(fileNameOrUri: String?): String {
    val clean = fileNameOrUri?.substringBefore('?')?.substringBefore('#')?.trim()?.lowercase().orEmpty()
    return when {
        clean.endsWith(".vtt") -> "text/vtt"
        clean.endsWith(".ass") || clean.endsWith(".ssa") -> "text/x-ssa"
        clean.endsWith(".ttml") || clean.endsWith(".xml") -> "application/ttml+xml"
        else -> "application/x-subrip"
    }
}

fun resolveVideoMimeType(fileNameOrUri: String?): String {
    val clean = fileNameOrUri?.substringBefore('?')?.substringBefore('#')?.trim()?.lowercase().orEmpty()
    return when {
        clean.endsWith(".mkv") -> "video/x-matroska"
        clean.endsWith(".webm") -> "video/webm"
        clean.endsWith(".mov") -> "video/quicktime"
        clean.endsWith(".ts") || clean.endsWith(".m2ts") -> "video/mp2t"
        clean.endsWith(".avi") -> "video/x-msvideo"
        clean.endsWith(".flv") -> "video/x-flv"
        clean.endsWith(".3gp") -> "video/3gpp"
        else -> "video/mp4"
    }
}

fun localVideoProgressKey(displayName: String?, sizeBytes: Long, uriString: String?): String {
    val named = displayName?.trim().orEmpty()
    return if (named.isNotEmpty() && sizeBytes > 0L) "$named|$sizeBytes" else uriString?.trim().orEmpty()
}

fun shouldRestoreLocalProgress(savedMs: Long, durationMs: Long): Boolean =
    savedMs >= 5_000L && (durationMs <= 0L || savedMs < durationMs - 5_000L)

fun shouldClearLocalProgress(positionMs: Long, durationMs: Long): Boolean =
    durationMs > 0L && positionMs >= durationMs - 5_000L

fun parseHttpRangeHeader(header: String?, totalLength: Long): LongRange? {
    if (totalLength <= 0L || header.isNullOrBlank()) return null
    val raw = header.trim()
    if (!raw.startsWith("bytes=", ignoreCase = true)) return null
    val spec = raw.substringAfter('=').substringBefore(',').trim()
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val startStr = spec.substring(0, dash).trim()
    val endStr = spec.substring(dash + 1).trim()
    if (startStr.isEmpty()) {
        val suffix = endStr.toLongOrNull() ?: return null
        if (suffix <= 0L) return null
        val start = (totalLength - suffix).coerceAtLeast(0L)
        return start until totalLength
    }
    val start = startStr.toLongOrNull() ?: return null
    if (start < 0L || start >= totalLength) return null
    val end = if (endStr.isEmpty()) {
        totalLength - 1L
    } else {
        val parsed = endStr.toLongOrNull() ?: return null
        if (parsed < start) return null
        parsed.coerceAtMost(totalLength - 1L)
    }
    return start..end
}

fun shouldAutoLandscape(videoWidth: Int, videoHeight: Int, isTablet: Boolean): Boolean? {
    if (isTablet || videoWidth <= 0 || videoHeight <= 0) return null
    return videoWidth > videoHeight
}

fun clampLocalSeekMs(targetMs: Long, durationMs: Long): Long {
    val safeTarget = targetMs.coerceAtLeast(0L)
    return if (durationMs > 0L) safeTarget.coerceAtMost(durationMs) else safeTarget
}

fun formatLocalSpeedLabel(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return when {
        rounded % 1f == 0f -> "${rounded.toInt()}.0x"
        (rounded * 10f) % 1f == 0f -> "${rounded}x"
        else -> "${rounded}x"
    }
}

fun formatLocalDurationMs(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

fun resolveLocalVideoAspectRatio(width: Int, height: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return 16 to 9
    val ratio = width.toFloat() / height.toFloat()
    val minRatio = 0.42f
    val maxRatio = 2.38f
    return when {
        ratio < minRatio -> (minRatio * 1000f).roundToInt() to 1000
        ratio > maxRatio -> (maxRatio * 1000f).roundToInt() to 1000
        else -> width to height
    }
}
