package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackSourceRefresher
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.PlaybackVideoTarget
import com.aritxonly.bdfun.core.application.RefreshedPlaybackSource
import com.aritxonly.bdfun.core.application.buildPlaybackDashSource
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.isDolbyVisionQuality
import com.aritxonly.bdfun.core.domain.isSameMediaResource
import com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls
import com.aritxonly.bdfun.core.model.video.PlayInfo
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
    onRefreshPlayInfo: (suspend () -> Pair<PlayInfo, () -> Unit>?)? = null,
) {
    val slot = LocalPortraitSlot.current
    val activity = LocalContext.current as? android.app.Activity
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val bvid = media.bvid
    val info = media.playbackInfo(ui)
    val quality = media.quality
    val usingFallback by ui.usingFallback
    val usingOriginal by ui.usingOriginal
    val audioOnly by ui.fsAudioOnly
    val audioRevision by ui.audioSourceRevision
    val mediaKey = "$bvid:${presentation.fullscreenInfo.currentCid}"
    // audioOnly 进 key：退出听视频时要按当时的档位重新起播（听视频期间被跳过的档位切换会在这里补上）。
    LaunchedEffect(mediaKey, info, quality, media.autoQuality, usingFallback, usingOriginal, audioOnly, audioRevision) {
        playback.setAutomaticVideoQuality(media.autoQuality)
        preparePlayerSource(
            playback = playback,
            media = media,
            presentation = presentation,
            ui = ui,
            diagnostics = diagnostics,
            autoPlay = autoPlay,
            progress = progress,
            resumePlayback = resumePlayback,
            slot = slot,
            activity = activity,
            lifecycle = lifecycle,
            onRefreshPlayInfo = onRefreshPlayInfo,
        )
    }
}

private suspend fun preparePlayerSource(
    playback: VideoPlaybackPlatform,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder,
    diagnostics: PlayerDiagnostics,
    autoPlay: () -> Boolean,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository,
    resumePlayback: () -> Boolean,
    slot: PortraitPlaybackSlot?,
    activity: android.app.Activity?,
    lifecycle: Lifecycle,
    onRefreshPlayInfo: (suspend () -> Pair<PlayInfo, () -> Unit>?)?,
) {
    val bvid = media.bvid
    val info = media.playbackInfo(ui)
    val quality = media.quality
    val usingFallback = ui.usingFallback.value
    val usingOriginal = ui.usingOriginal.value
    val audioOnly = ui.fsAudioOnly.value
    val mediaKey = "$bvid:${presentation.fullscreenInfo.currentCid}"
    val activeAudioPref = resolveActiveAudioPreference(ui, mediaKey, ui.audioPreference.value)
    val source = resolvePlaybackSourceUrls(
        quality, info, usingOriginal, usingFallback,
        supportsDolbyAudio = playback.supportsDolbyAudio, audioPreference = activeAudioPref,
    ) ?: run {
        diagnostics.log(
            "PLAYER",
            "no-source bvid=$bvid q=${quality?.id} hasInfo=${info != null} " +
                "qualities=${info?.qualities?.size ?: 0} usingOriginal=$usingOriginal usingFallback=$usingFallback",
        )
        if (info != null && info.qualities.isEmpty() && info.fallbackUrl.isNullOrBlank()) {
            diagnostics.toast("播放地址为空，已记录日志")
        }
        return
    }
    val url = source.videoUrl
    val audioUrl = source.audioUrl
    ui.audioMuxedOnlyFallback.value = audioOnly && info != null &&
        (usingFallback || (info.audioUrl.isNullOrBlank() && !info.fallbackUrl.isNullOrBlank()))
    diagnostics.log(
        "PLAYER",
        "source bvid=$bvid q=${quality?.id} auto=${media.autoQuality} usingOriginal=$usingOriginal " +
            "usingFallback=$usingFallback video=${describeMediaUrl(url)} audio=${describeMediaUrl(audioUrl)}",
    )
    val allowCanonicalMatch = playback.state.value.error == null && !usingOriginal && !usingFallback
    val enablingAuto = media.autoQuality && !ui.preparedAutoQuality.value && !audioOnly
    if (!enablingAuto && isUnchangedMediaSource(ui, mediaKey, audioOnly, url, audioUrl, allowCanonicalMatch)) {
        if (!media.autoQuality && !audioOnly && ui.preparedAutoQuality.value && quality != null) {
            playback.selectVideoQuality(quality.id)
        }
        ui.preparedAutoQuality.value = media.autoQuality
        diagnostics.log("PLAYER", "source-keep bvid=$bvid q=${quality?.id} audioOnly=$audioOnly")
        return
    }
    val dash = if (usingOriginal || usingFallback) null else info?.let {
        buildPlaybackDashSource(it, quality?.id ?: 0, audioOnly = audioOnly)
    }
    val previousKey = ui.preparedMediaKey.value
    if (resumePlayback() && previousKey != null && previousKey != mediaKey) {
        val previous = previousKey.split(":")
        val tick = playback.refresh()
        progress.save(previous[0], previous.getOrNull(1)?.toLongOrNull() ?: 0L, tick.positionMs, tick.durationMs)
    }
    val skipLocalResumeForAudioSwitch = audioOnly && previousKey != null && previousKey != mediaKey
    val localResume = if (!skipLocalResumeForAudioSwitch && resumePlayback() &&
        previousKey != mediaKey && presentation.resumePositionMs <= 0L
    ) {
        progress.resumeFor(bvid, presentation.fullscreenInfo.currentCid)
    } else 0L
    val effectiveAutoPlay = awaitEffectiveAutoPlay(activity, lifecycle, playback, autoPlay()) ?: return
    ui.preparedMediaKey.value = mediaKey
    ui.preparedAutoQuality.value = media.autoQuality
    ui.preparedVideoUrl.value = if (audioOnly && (dash == null || dash.audioOnly) && !audioUrl.isNullOrBlank()) null else url
    ui.preparedAudioUrl.value = audioUrl
    val next = buildNextPlaybackSource(
        bvid, url, audioUrl, mediaKey, playback.userAgent,
        if (presentation.resumePositionMs > 0L) presentation.resumePositionMs else localResume,
        effectiveAutoPlay, ui.speed.floatValue, info?.fallbackUrl?.takeIf { it.isNotBlank() }, dash, quality?.videoTarget(), audioOnly,
    )
    val refresher = if (onRefreshPlayInfo != null && !url.startsWith("file://", ignoreCase = true)) {
        buildPlaybackSourceRefresher(
            bvid, mediaKey, quality, audioOnly, playback, ui, activeAudioPref,
            speedProvider = { ui.speed.floatValue }, onRefreshPlayInfo = onRefreshPlayInfo, log = diagnostics.log,
        )
    } else null
    if (audioOnly) playback.setVideoEnabled(false)
    if (slot != null) slot.prepare(next, refresher) else playback.prepare(next, refresher)
}

private fun buildPlaybackSourceRefresher(
    bvid: String,
    mediaKey: String,
    quality: Quality?,
    audioOnly: Boolean,
    playback: VideoPlaybackPlatform,
    ui: VideoPlayerUiStateHolder,
    activeAudioPref: PlaybackAudioPreference,
    speedProvider: () -> Float,
    onRefreshPlayInfo: suspend () -> Pair<PlayInfo, () -> Unit>?,
    log: (String, String) -> Unit,
): PlaybackSourceRefresher = PlaybackSourceRefresher {
    val (freshInfo, commitInfo) = onRefreshPlayInfo() ?: return@PlaybackSourceRefresher null
    val freshQuality = freshInfo.qualities.firstOrNull { it.id == quality?.id } ?: quality
    val freshUrls = resolvePlaybackSourceUrls(
        freshQuality, freshInfo, usingOriginal = false, usingFallback = false,
        supportsDolbyAudio = playback.supportsDolbyAudio, audioPreference = activeAudioPref,
    ) ?: resolvePlaybackSourceUrls(
        freshQuality, freshInfo, ui.usingOriginal.value, ui.usingFallback.value,
        supportsDolbyAudio = playback.supportsDolbyAudio, audioPreference = activeAudioPref,
    ) ?: return@PlaybackSourceRefresher null
    val freshDash = buildPlaybackDashSource(freshInfo, freshQuality?.id ?: 0, audioOnly = audioOnly)
    val preparedVideo = if (audioOnly && (freshDash == null || freshDash.audioOnly) && !freshUrls.audioUrl.isNullOrBlank()) null else freshUrls.videoUrl
    log("PLAYER", "source-refreshed bvid=$bvid q=${freshQuality?.id}")
    val freshSource = buildNextPlaybackSource(
        bvid = bvid,
        videoUrl = freshUrls.videoUrl,
        audioUrl = freshUrls.audioUrl,
        mediaKey = mediaKey,
        userAgent = playback.userAgent,
        resumePositionMs = 0L,
        autoPlay = true,
        speed = speedProvider(),
        castUrl = freshInfo.fallbackUrl?.takeIf { it.isNotBlank() },
        dash = freshDash,
        videoTarget = freshQuality?.videoTarget(),
        audioOnly = audioOnly,
    )
    RefreshedPlaybackSource(source = freshSource) {
        ui.preparedMediaKey.value = mediaKey
        ui.preparedVideoUrl.value = preparedVideo
        ui.preparedAudioUrl.value = freshUrls.audioUrl
        ui.usingOriginal.value = false
        ui.usingFallback.value = false
        commitInfo()
    }
}

private fun resolveActiveAudioPreference(
    ui: VideoPlayerUiStateHolder,
    mediaKey: String,
    currentPreference: com.aritxonly.bdfun.core.domain.PlaybackAudioPreference,
): com.aritxonly.bdfun.core.domain.PlaybackAudioPreference {
    if (ui.preparedMediaKey.value != null && ui.preparedMediaKey.value != mediaKey) {
        ui.audioPreference.value = ui.defaultAudioPreference
        return ui.defaultAudioPreference
    }
    return currentPreference
}

private fun isUnchangedMediaSource(
    ui: VideoPlayerUiStateHolder,
    mediaKey: String,
    audioOnly: Boolean,
    videoUrl: String,
    audioUrl: String?,
    allowCanonicalMatch: Boolean,
): Boolean {
    if (ui.preparedMediaKey.value != mediaKey) return false
    val sameUrl: (String?, String?) -> Boolean = if (allowCanonicalMatch) ::isSameMediaResource else { a, b -> a == b }
    // 听视频没有画面，只有声音：音轨没变就不必重建播放器；退出听视频后再按当前画质补切。
    return if (audioOnly) {
        sameUrl(ui.preparedAudioUrl.value, audioUrl) &&
            (audioUrl != null || sameUrl(ui.preparedVideoUrl.value, videoUrl))
    } else {
        sameUrl(ui.preparedVideoUrl.value, videoUrl) && sameUrl(ui.preparedAudioUrl.value, audioUrl)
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
