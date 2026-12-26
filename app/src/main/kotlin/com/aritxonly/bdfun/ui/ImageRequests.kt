package com.aritxonly.bdfun.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.Extras
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations

internal const val PLAYER_COVER_CACHE_SIZE = 720
internal const val PLAYER_BACKDROP_CACHE_SIZE = 96

private val SharedLowResBlur = LowResBlurTransformation(maxDim = PLAYER_BACKDROP_CACHE_SIZE)
private val RetryAttemptExtraKey = Extras.Key(default = 0)

/**
 * 列表项会在滚动/状态变化时反复重组。把 ImageRequest 记住，避免每次都新建请求对象，
 * 也让 Coil 能稳定复用同一份缓存 key。
 */
@Composable
internal fun rememberImageRequest(
    data: Any?,
    /** 列表里默认不做淡入：滚动时大量 crossfade 会同时跑动画，是列表掉帧的常见来源。 */
    crossfade: Boolean = false,
    /** 给列表缩略图一个解码上限，避免原图尺寸直接进内存/纹理。 */
    size: Int? = null,
    readablePixels: Boolean = false,
    bypassCache: Boolean = false,
    retryKey: Int = 0,
): ImageRequest {
    val context = LocalContext.current
    return remember(data, crossfade, size, readablePixels, bypassCache, retryKey) {
        buildImageRequest(context, data, crossfade, size, readablePixels, bypassCache, retryKey)
    }
}

internal fun buildImageRequest(
    context: Context,
    data: Any?,
    crossfade: Boolean = false,
    size: Int? = null,
    readablePixels: Boolean = false,
    bypassCache: Boolean = false,
    retryKey: Int = 0,
): ImageRequest = ImageRequest.Builder(context)
    .data(data)
    .crossfade(crossfade)
    .apply {
        if (size != null) size(size)
        if (readablePixels) allowHardware(false)
        if (bypassCache) {
            memoryCachePolicy(CachePolicy.WRITE_ONLY)
            diskCachePolicy(CachePolicy.WRITE_ONLY)
        }
        if (retryKey > 0) {
            extras.set(RetryAttemptExtraKey, retryKey)
        }
    }
    .build()

@Composable
internal fun rememberBackdropImageRequest(data: Any?): ImageRequest {
    val context = LocalContext.current
    return remember(data) {
        ImageRequest.Builder(context)
            .data(data)
            .size(PLAYER_BACKDROP_CACHE_SIZE)
            .allowHardware(false)
            .crossfade(false)
            .transformations(SharedLowResBlur)
            .build()
    }
}

internal const val MAX_COVER_AUTO_RETRIES = 3

internal data class CoverRequestSpec(
    val url: String,
    val bypassCache: Boolean,
    val retryKey: Int,
)

internal fun normalizeCoverUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return when {
        trimmed.startsWith("//") -> "https:$trimmed"
        trimmed.startsWith("http://") -> "https://${trimmed.removePrefix("http://")}"
        else -> trimmed
    }
}

internal fun stripBiliCoverResizeSuffix(url: String): String {
    if (url.isBlank()) return ""
    val qIdx = url.indexOf('?').let { if (it >= 0) it else url.length }
    val fIdx = url.indexOf('#').let { if (it >= 0) it else url.length }
    val cut = minOf(qIdx, fIdx)
    val basePart = url.substring(0, cut)
    val schemeEnd = basePart.indexOf("://")
    val pathStart = if (schemeEnd >= 0) basePart.indexOf('/', schemeEnd + 3) else 0
    if (pathStart < 0) return url
    val atIdx = basePart.indexOf('@', pathStart)
    return if (atIdx > pathStart) basePart.substring(0, atIdx) + url.substring(cut) else url
}

internal fun resolveCoverRequestSpec(rawUrl: String, attempt: Int): CoverRequestSpec {
    val primary = normalizeCoverUrl(rawUrl)
    if (primary.isEmpty()) return CoverRequestSpec("", bypassCache = false, retryKey = 0)
    return when {
        attempt <= 0 -> CoverRequestSpec(primary, bypassCache = false, retryKey = 0)
        attempt == 1 -> CoverRequestSpec(primary, bypassCache = true, retryKey = 1)
        else -> CoverRequestSpec(stripBiliCoverResizeSuffix(primary), bypassCache = true, retryKey = attempt)
    }
}

internal fun coverRetryDelayMs(attempt: Int): Long = when (attempt) {
    0 -> 600L
    1 -> 1500L
    else -> 3000L
}
