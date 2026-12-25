package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.PlaybackVideoTarget
import com.aritxonly.bdfun.core.application.buildPlaybackDashSource
import com.aritxonly.bdfun.core.domain.isDolbyVisionQuality
import com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.first

@Composable
fun BindPlayerSource(
    playback: VideoPlaybackPlatform,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder, diagnostics: PlayerDiagnostics, autoPlay: () -> Boolean,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository, resumePlayback: () -> Boolean,
) {
    val slot = LocalPortraitSlot.current
    val activity = LocalContext.current as? android.app.Activity
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val bvid = media.bvid
    val info = media.playbackInfo(ui)
    val quality = media.quality
    val autoQuality = media.autoQuality
    val resumePositionMs = presentation.resumePositionMs
    val usingFallback by ui.usingFallback
    val usingOriginal by ui.usingOriginal
    val audioOnly by ui.fsAudioOnly
    val speed by ui.speed
    val audioPreference by ui.audioPreference
    val audioRevision by ui.audioSourceRevision
    val mediaKey = "$bvid:${presentation.fullscreenInfo.currentCid}"
    // audioOnly 进 key：退出听视频时要按当时的档位重新起播（听视频期间被跳过的档位切换会在这里补上）。
    LaunchedEffect(mediaKey, info, quality, usingFallback, usingOriginal, audioOnly, audioRevision) {
        val activeAudioPref = resolveActiveAudioPreference(ui, mediaKey, audioPreference)
        val source = resolvePlaybackSourceUrls(
            quality, info, usingOriginal, usingFallback,
            supportsDolbyAudio = playback.supportsDolbyAudio,
            audioPreference = activeAudioPref,
        ) ?: run {
            diagnostics.log(
                "PLAYER",
                "no-source bvid=$bvid q=${quality?.id} hasInfo=${info != null} " +
                    "qualities=${info?.qualities?.size ?: 0} " +
                    "usingOriginal=$usingOriginal usingFallback=$usingFallback",
            )
            if (info != null && info.qualities.isEmpty() && info.fallbackUrl.isNullOrBlank()) {
                diagnostics.toast("播放地址为空，已记录日志")
            }
            return@LaunchedEffect
        }
        val url = source.videoUrl
        val audioUrl = source.audioUrl
        diagnostics.log(
            "PLAYER",
            "source bvid=$bvid q=${quality?.id} auto=$autoQuality " +
                "usingOriginal=$usingOriginal usingFallback=$usingFallback " +
                "video=${describeMediaUrl(url)} audio=${describeMediaUrl(audioUrl)}",
        )
        val unchanged = isUnchangedMediaSource(ui, mediaKey, audioOnly, url, audioUrl)
        if (unchanged) {
            diagnostics.log("PLAYER", "source-keep bvid=$bvid q=${quality?.id} audioOnly=$audioOnly")
            return@LaunchedEffect
        }
        // 具备完整 segment_base 时拼本地 MPD：之后同一视频换档只改轨道选择，
        // 不重建 MediaSource，音频解码器不会被释放（全屏升画质不断音）。
        val dash = if (usingOriginal || usingFallback) null else {
            info?.let { buildPlaybackDashSource(it, quality?.id ?: 0) }
        }
        val previousKey = ui.preparedMediaKey.value
        if (resumePlayback() && previousKey != null && previousKey != mediaKey) {
            val previous = previousKey.split(":")
            val tick = playback.refresh()
            progress.save(previous[0], previous.getOrNull(1)?.toLongOrNull() ?: 0L, tick.positionMs, tick.durationMs)
        }
        val localResume = if (resumePlayback() && previousKey != mediaKey && resumePositionMs <= 0L) {
            progress.resumeFor(bvid, presentation.fullscreenInfo.currentCid)
        } else 0L
        val effectiveAutoPlay = awaitEffectiveAutoPlay(activity, lifecycle, playback, autoPlay()) ?: return@LaunchedEffect
        ui.preparedMediaKey.value = mediaKey
        ui.preparedVideoUrl.value = if (audioOnly && dash == null && !audioUrl.isNullOrBlank()) null else url
        ui.preparedAudioUrl.value = audioUrl
        val next = buildNextPlaybackSource(
            bvid, url, audioUrl, mediaKey, playback.userAgent,
            if (resumePositionMs > 0L) resumePositionMs else localResume,
            effectiveAutoPlay, speed, info?.fallbackUrl?.takeIf { it.isNotBlank() }, dash, quality?.videoTarget(), audioOnly,
        )
        if (audioOnly) playback.setVideoEnabled(false)
        if (slot != null) slot.prepare(next) else playback.prepare(next)
    }
}

private fun resolveActiveAudioPreference(
    ui: VideoPlayerUiStateHolder,
    mediaKey: String,
    currentPreference: com.aritxonly.bdfun.core.domain.PlaybackAudioPreference,
): com.aritxonly.bdfun.core.domain.PlaybackAudioPreference {
    if (ui.preparedMediaKey.value != null && ui.preparedMediaKey.value != mediaKey) {
        ui.audioPreference.value = com.aritxonly.bdfun.core.domain.PlaybackAudioPreference.Auto
        return com.aritxonly.bdfun.core.domain.PlaybackAudioPreference.Auto
    }
    return currentPreference
}

private fun isUnchangedMediaSource(
    ui: VideoPlayerUiStateHolder,
    mediaKey: String,
    audioOnly: Boolean,
    videoUrl: String,
    audioUrl: String?,
): Boolean {
    if (ui.preparedMediaKey.value != mediaKey) return false
    // 听视频没有画面，只有声音：音轨没变就不必重建播放器；退出听视频后再按当前画质补切。
    return if (audioOnly) {
        ui.preparedAudioUrl.value == audioUrl &&
            (audioUrl != null || ui.preparedVideoUrl.value == videoUrl)
    } else {
        ui.preparedVideoUrl.value == videoUrl && ui.preparedAudioUrl.value == audioUrl
    }
}

private fun buildNextPlaybackSource(
    bvid: String,
    videoUrl: String,
    audioUrl: String?,
    mediaKey: String,
    userAgent: String,
    resumePositionMs: Long,
    autoPlay: Boolean,
    speed: Float,
    castUrl: String?,
    dash: com.aritxonly.bdfun.core.application.PlaybackDashSource?,
    videoTarget: PlaybackVideoTarget?,
    audioOnly: Boolean,
) = PlaybackSource(
    videoUrl = videoUrl,
    audioUrl = audioUrl,
    mediaKey = mediaKey,
    headers = mapOf("Referer" to "https://www.bilibili.com/video/$bvid/"),
    userAgent = userAgent,
    resumePositionMs = resumePositionMs,
    autoPlay = autoPlay,
    speed = speed,
    castUrl = castUrl,
    dash = dash,
    videoTarget = videoTarget,
    audioOnly = audioOnly,
)

private fun VideoMediaInput.playbackInfo(ui: VideoPlayerUiStateHolder) =
    if (ui.usingFallback.value && ui.compatibilityUrl != null) info?.copy(fallbackUrl = ui.compatibilityUrl) else info

private suspend fun awaitEffectiveAutoPlay(
    activity: android.app.Activity?,
    lifecycle: Lifecycle,
    playback: PlaybackController,
    autoPlay: Boolean,
): Boolean? {
    if (activity?.isFinishing == true || activity?.isDestroyed == true) return null
    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
        !playback.refresh().playWhenReady && !lifecycle.awaitPlaybackWindow()) return null
    if (activity?.isFinishing == true || activity?.isDestroyed == true) return null
    return autoPlay && (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || playback.refresh().playWhenReady)
}

private suspend fun Lifecycle.awaitPlaybackWindow(): Boolean =
    currentStateFlow.first { it == Lifecycle.State.RESUMED || it == Lifecycle.State.DESTROYED } ==
        Lifecycle.State.RESUMED

internal fun Quality.videoTarget() = PlaybackVideoTarget(
    qualityId = id,
    mode = when {
        isDolbyVisionQuality(this) -> PlaybackVideoOutputMode.DolbyVision
        id == 125 || codec.contains("hdr", ignoreCase = true) ||
            codec.contains("dovi", ignoreCase = true) -> PlaybackVideoOutputMode.Hdr
        else -> PlaybackVideoOutputMode.Standard
    },
)
