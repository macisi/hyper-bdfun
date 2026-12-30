package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.application.PlaybackDashSource
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackSourceRefresher
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.PlaybackVideoTarget
import com.aritxonly.bdfun.core.application.RefreshedPlaybackSource
import com.aritxonly.bdfun.core.application.buildPlaybackDashSource
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.PlaybackProgressRepository
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.domain.isDolbyVisionQuality
import com.aritxonly.bdfun.core.domain.isSameMediaResource
import com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoDetail
import java.net.URI

/** 播放源协调器对外暴露的精简只读 UI 快照；内部恢复/去重/兼容流状态保持私有。 */
data class PlayerSourceUiState(
    val preparedMediaKey: String? = null,
    val renderedMediaKey: String? = null,
    val usingFallback: Boolean = false,
    val audioPreference: PlaybackAudioPreference = PlaybackAudioPreference.Auto,
    val audioMuxedOnlyFallback: Boolean = false,
)

/** 退出播放页交棒后台时读取的只读播放源快照。 */
data class PlayerSourceHandoffSnapshot(
    val mediaKey: String? = null,
    val videoUrl: String? = null,
    val audioUrl: String? = null,
    val audioPreference: PlaybackAudioPreference = PlaybackAudioPreference.Auto,
)

/** 从后台交棒或竖屏常驻槽回收时回填的初始源状态。 */
data class PlayerSourceInitialState(
    val preparedMediaKey: String? = null,
    val preparedVideoUrl: String? = null,
    val preparedAudioUrl: String? = null,
    val renderedMediaKey: String? = null,
    val audioPreference: PlaybackAudioPreference = PlaybackAudioPreference.Auto,
    val initialAudioFallbackActive: Boolean = false,
)

/** 单次播放源同步请求；仅含不可变值字段以支持确定性去重。 */
data class PlayerSourceRequest(
    val bvid: String,
    val cid: Long,
    val info: PlayInfo?,
    val quality: Quality?,
    val autoQuality: Boolean,
    val audioOnly: Boolean,
    val resumePositionMs: Long = 0L,
    val detail: VideoDetail? = null,
) {
    val mediaKey: String get() = "$bvid:$cid"
}

/** 窄起播下沉端口：普通模式直连播放器，竖屏信息流由 PortraitPlaybackSlot 拦截复用。 */
fun interface PlayerSourcePrepareSink {
    fun prepare(source: PlaybackSource, refresher: PlaybackSourceRefresher?)
}

/** 窄兼容流解析端口：DASH 原源/durl 均失败时按需拉取带音频渐进兼容流，与投屏完全解耦。 */
fun interface CompatibilityStreamResolver {
    suspend fun resolve(request: VideoStreamRequest): String?
}

/** 窄宿主窗口闸门：等待页面进入可起播生命周期并裁决有效 autoPlay，宿主销毁时返回 null。 */
fun interface PlaybackWindowGate {
    suspend fun awaitEffectiveAutoPlay(requestedAutoPlay: Boolean): Boolean?
}

/** 播放源协调器的诊断与终端失败回调。 */
class PlayerSourceDiagnostics(
    val log: (tag: String, message: String) -> Unit = { _, _ -> },
    val toast: (message: String) -> Unit = {},
    val onTerminalError: (bvid: String) -> Unit = {},
)

/** 播放源协调器的外部平台与设置端口集合。 */
class PlayerSourcePorts(
    val userAgent: String,
    val supportsDolbyAudio: Boolean,
    val progress: PlaybackProgressRepository,
    val prepareSink: PlayerSourcePrepareSink,
    val setVideoEnabled: (Boolean) -> Unit = {},
    val compatibilityStream: CompatibilityStreamResolver = CompatibilityStreamResolver { null },
    val windowGate: PlaybackWindowGate = PlaybackWindowGate { it },
    val autoPlay: () -> Boolean = { true },
    val resumePlayback: () -> Boolean = { true },
    val speed: () -> Float = { 1f },
    val defaultAudioPreference: () -> PlaybackAudioPreference = { PlaybackAudioPreference.Auto },
    val diagnostics: PlayerSourceDiagnostics = PlayerSourceDiagnostics(),
)

internal fun createPlaybackSource(
    bvid: String,
    videoUrl: String,
    audioUrl: String?,
    mediaKey: String,
    userAgent: String,
    resumePositionMs: Long,
    autoPlay: Boolean,
    speed: Float,
    castUrl: String?,
    dash: PlaybackDashSource?,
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

internal fun describeMediaUrlForLog(url: String?): String {
    if (url.isNullOrBlank()) return "none"
    return try {
        val uri = URI(url)
        "${uri.host}${uri.path}"
    } catch (_: Exception) {
        "invalid"
    }
}

internal fun Quality.videoTarget() = PlaybackVideoTarget(
    qualityId = id,
    mode = when {
        isDolbyVisionQuality(this) -> PlaybackVideoOutputMode.DolbyVision
        id == 125 || codec.contains("hdr", ignoreCase = true) ||
            codec.contains("dovi", ignoreCase = true) -> PlaybackVideoOutputMode.Hdr
        else -> PlaybackVideoOutputMode.Standard
    },
)

internal data class ResetAnchor(
    val bvid: String,
    val cid: Long,
    val info: PlayInfo?,
    val manualQualityId: Int?,
)

internal fun isAudioMuxedOnly(audioOnly: Boolean, info: PlayInfo?, usingFallback: Boolean): Boolean =
    audioOnly && info != null &&
        (usingFallback || (info.audioUrl.isNullOrBlank() && !info.fallbackUrl.isNullOrBlank()))

internal fun resolveCommittedVideoUrl(
    audioOnly: Boolean,
    dash: PlaybackDashSource?,
    videoUrl: String,
    audioUrl: String?,
): String? = if (audioOnly && (dash == null || dash.audioOnly) && !audioUrl.isNullOrBlank()) null else videoUrl

internal data class PreparedSourceSnapshot(
    val mediaKey: String? = null,
    val autoQuality: Boolean = false,
    val videoUrl: String? = null,
    val audioUrl: String? = null,
    val usingOriginal: Boolean = false,
    val usingFallback: Boolean = false,
)

internal fun isSameRecoverySource(
    quality: Quality?,
    info: PlayInfo?,
    audioOnly: Boolean,
    supportsDolbyAudio: Boolean,
    audioPreference: PlaybackAudioPreference,
): Boolean {
    val original = resolvePlaybackSourceUrls(
        quality, info, usingOriginal = true, usingFallback = false,
        supportsDolbyAudio = supportsDolbyAudio, audioPreference = audioPreference,
    )
    val mirror = resolvePlaybackSourceUrls(
        quality, info, usingOriginal = false, usingFallback = false,
        supportsDolbyAudio = supportsDolbyAudio, audioPreference = audioPreference,
    )
    if (original == mirror) return true
    return audioOnly && !original?.audioUrl.isNullOrBlank() && original.audioUrl == mirror?.audioUrl
}

internal fun canKeepPreparedSource(
    prepared: PreparedSourceSnapshot,
    mediaKey: String,
    audioOnly: Boolean,
    videoUrl: String,
    audioUrl: String?,
    usingOriginal: Boolean,
    usingFallback: Boolean,
    playerHasError: Boolean,
): Boolean {
    if (playerHasError || prepared.mediaKey != mediaKey) return false
    if (prepared.usingOriginal != usingOriginal || prepared.usingFallback != usingFallback) return false
    val allowCanonical = !usingOriginal && !usingFallback
    val sameUrl: (String?, String?) -> Boolean = if (allowCanonical) ::isSameMediaResource else { a, b -> a == b }
    return if (audioOnly) {
        sameUrl(prepared.audioUrl, audioUrl) && (audioUrl != null || sameUrl(prepared.videoUrl, videoUrl))
    } else {
        sameUrl(prepared.videoUrl, videoUrl) && sameUrl(prepared.audioUrl, audioUrl)
    }
}

internal data class LiveRefreshContext(
    val quality: Quality?,
    val audioOnly: Boolean,
    val audioPreference: PlaybackAudioPreference,
    val usingOriginal: Boolean,
    val usingFallback: Boolean,
    val positionMs: Long,
)

internal data class RefreshedSourceCommit(
    val mediaKey: String,
    val freshInfo: PlayInfo,
    val preparedVideoUrl: String?,
    val preparedAudioUrl: String?,
    val audioOnly: Boolean,
)

internal fun createSourceRefresher(
    bvid: String,
    mediaKey: String,
    ports: PlayerSourcePorts,
    readContext: () -> LiveRefreshContext,
    onRefreshPlayInfo: suspend () -> Pair<PlayInfo, () -> Unit>?,
    onCommit: (RefreshedSourceCommit, () -> Unit) -> Unit,
): PlaybackSourceRefresher = PlaybackSourceRefresher {
    val (freshInfo, commitInfo) = onRefreshPlayInfo() ?: return@PlaybackSourceRefresher null
    val ctx = readContext()
    val freshQuality = freshInfo.qualities.firstOrNull { it.id == ctx.quality?.id } ?: ctx.quality
    val freshUrls = resolvePlaybackSourceUrls(
        freshQuality, freshInfo, usingOriginal = false, usingFallback = false,
        supportsDolbyAudio = ports.supportsDolbyAudio, audioPreference = ctx.audioPreference,
    ) ?: resolvePlaybackSourceUrls(
        freshQuality, freshInfo, ctx.usingOriginal, ctx.usingFallback,
        supportsDolbyAudio = ports.supportsDolbyAudio, audioPreference = ctx.audioPreference,
    ) ?: return@PlaybackSourceRefresher null
    val freshDash = buildPlaybackDashSource(freshInfo, freshQuality?.id ?: 0, audioOnly = ctx.audioOnly)
    val preparedVideo = resolveCommittedVideoUrl(ctx.audioOnly, freshDash, freshUrls.videoUrl, freshUrls.audioUrl)
    ports.diagnostics.log("PLAYER", "source-refreshed bvid=$bvid q=${freshQuality?.id} audioOnly=${ctx.audioOnly}")
    val freshSource = createPlaybackSource(
        bvid, freshUrls.videoUrl, freshUrls.audioUrl, mediaKey, ports.userAgent,
        ctx.positionMs.coerceAtLeast(0L), true, ports.speed(),
        freshInfo.fallbackUrl?.takeIf { it.isNotBlank() }, freshDash, freshQuality?.videoTarget(), ctx.audioOnly,
    )
    RefreshedPlaybackSource(source = freshSource) {
        onCommit(RefreshedSourceCommit(mediaKey, freshInfo, preparedVideo, freshUrls.audioUrl, ctx.audioOnly), commitInfo)
    }
}
