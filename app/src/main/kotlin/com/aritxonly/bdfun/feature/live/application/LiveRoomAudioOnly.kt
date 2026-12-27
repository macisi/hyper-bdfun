package com.aritxonly.bdfun.feature.live.application

import com.aritxonly.bdfun.core.domain.resolveLiveFallbackQuality
import com.aritxonly.bdfun.core.model.live.LiveStream
import kotlinx.coroutines.flow.update

internal suspend fun LiveRoomStateHolder.resolveAudioOnlyStream(
    roomId: Long,
    quality: Int,
    prevUrl: String?,
): Pair<LiveStream?, Boolean> {
    val audioStream = read { access.livePlayUrl(roomId, quality, audioOnly = true) }
        ?.takeIf { it.url.isNotBlank() }
    val videoBaseline = lastVideoStreamUrl ?: prevUrl
    if (audioStream != null && audioStream.url != videoBaseline) return audioStream to false
    val fallbackQn = resolveLiveFallbackQuality(mutable.value.content.qualities)
    val fallbackStream = if (fallbackQn != null && fallbackQn != quality) {
        read { access.livePlayUrl(roomId, fallbackQn, audioOnly = false) }?.takeIf { it.url.isNotBlank() }
    } else null
    return (fallbackStream ?: audioStream) to true
}

internal suspend fun LiveRoomStateHolder.enableAudioOnly(roomId: Long) {
    val currentQuality = mutable.value.playback.quality
    val prevUrl = mutable.value.playback.url
    val (nextStream, fallbackActive) = resolveAudioOnlyStream(roomId, currentQuality, prevUrl)
    if (!mutable.value.playback.audioOnly) return
    playback.setVideoEnabled(false)
    val nextUrl = nextStream?.url
    mutable.update {
        it.copy(
            playback = it.playback.copy(
                url = nextUrl ?: it.playback.url,
                audioOnlyFallbackActive = fallbackActive,
                error = if (nextUrl == null && prevUrl == null) "直播仅播声音切换失败，请稍后再试" else null,
            ),
        )
    }
    if (nextUrl != null && nextUrl != prevUrl) {
        lastStartedByHolderUrl = nextUrl
        startPlayback(nextUrl)
    }
}

internal suspend fun LiveRoomStateHolder.disableAudioOnly(roomId: Long) {
    val currentQuality = mutable.value.playback.quality
    val prevUrl = mutable.value.playback.url
    val wasFallback = mutable.value.playback.audioOnlyFallbackActive
    val restoredStream = read { access.livePlayUrl(roomId, currentQuality, audioOnly = false) }
        ?.takeIf { it.url.isNotBlank() }
    val restoredUrl = restoredStream?.url
    if (restoredUrl == null) {
        if (!wasFallback) {
            mutable.update { it.copy(playback = it.playback.copy(error = "恢复视频流失败，请稍后再试")) }
        } else {
            playback.setVideoEnabled(true)
            mutable.update {
                it.copy(playback = it.playback.copy(audioOnly = false, audioOnlyFallbackActive = false, error = "恢复原画质失败，已保持当前画面"))
            }
        }
        return
    }
    lastVideoStreamUrl = restoredUrl
    playback.setVideoEnabled(true)
    if (restoredUrl != prevUrl) lastStartedByHolderUrl = restoredUrl
    mutable.update { current ->
        val oriented = restoredStream?.portrait?.let { vertical -> current.content.room?.copy(portrait = vertical) }
        current.copy(
            content = if (oriented != null) current.content.copy(room = oriented) else current.content,
            playback = current.playback.copy(url = restoredUrl, audioOnly = false, audioOnlyFallbackActive = false, error = null),
        )
    }
    if (restoredUrl != prevUrl) startPlayback(restoredUrl)
}
