package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.AudioStream
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality

data class PlaybackSourceUrls(val videoUrl: String, val audioUrl: String?)
enum class PlaybackRecoveryAction { RetryOriginal, RetryFallback, Fail }

/** 保留旧播放器的null/空串区别与原始地址优先级，不额外清洗返回字段。 */
fun resolvePlaybackSourceUrls(
    quality: Quality?, info: PlayInfo?, usingOriginal: Boolean, usingFallback: Boolean,
    supportsDolbyAudio: Boolean = false,
    audioPreference: PlaybackAudioPreference = PlaybackAudioPreference.Auto,
): PlaybackSourceUrls? {
    val video = when {
        usingFallback -> info?.fallbackUrl
        usingOriginal -> quality?.rawVideoUrl?.takeIf { it.isNotBlank() }
            ?: info?.rawFallbackUrl?.takeIf { it.isNotBlank() }
            ?: quality?.videoUrl
            ?: info?.fallbackUrl
        else -> quality?.videoUrl ?: info?.fallbackUrl
    } ?: return null
    val standardAudio = info?.audioUrl?.let { url ->
        AudioStream(
            id = 30280,
            url = url,
            rawUrl = info.rawAudioUrl ?: url,
            bandwidth = info.audioBandwidth,
            codec = info.audioCodec,
            initRange = info.audioInitRange,
            indexRange = info.audioIndexRange,
        )
    }
    val preferred = choosePreferredAudioStream(
        standard = standardAudio,
        dolby = info?.dolbyAudio,
        flac = info?.flacAudio,
        supportsDolbyDecoder = supportsDolbyAudio,
        preference = audioPreference,
    )
    val audio = when {
        usingFallback -> null
        usingOriginal -> preferred?.rawUrl?.takeIf { it.isNotBlank() }
            ?: preferred?.url
            ?: info?.rawAudioUrl?.takeIf { it.isNotBlank() }
            ?: info?.audioUrl
        else -> preferred?.url ?: info?.audioUrl
    }
    return PlaybackSourceUrls(video, audio)
}

/** 403先试原视频/音轨地址，再试durl；仅有rawFallback不会触发第一步。 */
fun selectPlaybackRecovery(
    quality: Quality?, info: PlayInfo?, usingOriginal: Boolean, usingFallback: Boolean,
): PlaybackRecoveryAction = when {
    !usingOriginal && (!quality?.rawVideoUrl.isNullOrBlank() || !info?.rawAudioUrl.isNullOrBlank()) ->
        PlaybackRecoveryAction.RetryOriginal
    !usingFallback && !info?.fallbackUrl.isNullOrBlank() -> PlaybackRecoveryAction.RetryFallback
    else -> PlaybackRecoveryAction.Fail
}

/**
 * 提取媒体的规范化资源键（忽略 CDN 镜像域名与临时签名查询参数），
 * 避免重进回收播放页后因 `playurl` 轮换节点导致同一路音视频流被误判为换源重载。
 */
fun canonicalMediaResourceKey(url: String?): String? {
    val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
        val afterScheme = raw.substringAfter("://")
        val pathStart = afterScheme.indexOf('/')
        if (pathStart >= 0) {
            return afterScheme.substring(pathStart).substringBefore('?').substringBefore('#')
        }
    }
    return raw.substringBefore('?').substringBefore('#')
}

fun isSameMediaResource(first: String?, second: String?): Boolean {
    if (first == second) return true
    val left = canonicalMediaResourceKey(first) ?: return false
    val right = canonicalMediaResourceKey(second) ?: return false
    return left == right
}
