@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.aritxonly.bdfun.core.domain.buffering.BufferSession

internal data class BuiltMedia3Player(
    val player: ExoPlayer,
    val trackSelector: DefaultTrackSelector,
    val loadControl: StrategyLoadControl,
)

/**
 * 构建纯硬解零拷贝 ExoPlayer：
 * - 视频解码全路径锁定硬件解码器（剔除 `c2.android.*` 软解，避免零拷贝 `SurfaceView` 缺失 dataspace 绿屏）；
 * - 关停 ExoPlayer 内置盲目改帧率（`VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF`），统一交由播放器 VRR 控制器
 *   协同半屏评论 120Hz、全屏高刷弹幕、触控瞬时 120Hz 与全屏静止 LTPO `FIXED_SOURCE` 切帧；
 * - 挂载显式 [DefaultTrackSelector]，支持持久化硬解隧道播放（Tunneled Playback）动态启停。
 */
internal fun buildPlayerWithTrackSelector(
    context: Context,
    decoderMode: Int,
    buffering: BufferSession,
    loudnessEq: Boolean,
    diagnosticLog: ((String) -> Unit)?,
    network: PlaybackNetworkMonitor,
    automaticVideo: Media3AutomaticVideoQuality? = null,
): BuiltMedia3Player {
    val renderers = TeakAudioRenderersFactory(context, loudnessEq)
        .setEnableAudioTrackPlaybackParams(false)
        .configureVideoDecoder(decoderMode)
    val trackSelector = automaticVideo?.let { Media3AutomaticVideoTrackSelector(context, it) } ?: DefaultTrackSelector(context)
    val loadControl = StrategyLoadControl(buffering, diagnosticLog, network)
    val player = ExoPlayer.Builder(context, renderers)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        .setPlaybackLooper(HyperMediaPreloadManager.ensurePreloadLooper())
        .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setHandleAudioBecomingNoisy(true)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
                .build(),
            true,
        )
        .build()
    return BuiltMedia3Player(player, trackSelector, loadControl)
}

internal fun buildPlayer(
    context: Context,
    decoderMode: Int,
    buffering: BufferSession,
    loudnessEq: Boolean,
    diagnosticLog: ((String) -> Unit)?,
    network: PlaybackNetworkMonitor,
): ExoPlayer = buildPlayerWithTrackSelector(
    context = context,
    decoderMode = decoderMode,
    buffering = buffering,
    loudnessEq = loudnessEq,
    diagnosticLog = diagnosticLog,
    network = network,
).player

internal fun videoRendererFactory(context: Context, decoderMode: Int): DefaultRenderersFactory {
    val adapterFactory = VideoOnlyAsyncCodecAdapterFactory(context)
    return object : DefaultRenderersFactory(context) {
        override fun getCodecAdapterFactory() = adapterFactory
    }.configureVideoDecoder(decoderMode)
}

private fun DefaultRenderersFactory.configureVideoDecoder(mode: Int): DefaultRenderersFactory {
    // 非「禁回退」模式允许在同机型多个硬解器之间回退，但视频轨严禁落入无 dataspace 的软件解码器。
    setEnableDecoderFallback(mode != 3)
    setMediaCodecSelector(TeakHardwareVideoCodecSelector(mode))
    return this
}

internal class TeakHardwareVideoCodecSelector(
    private val mode: Int,
    private val lookup: (String, Boolean, Boolean) -> List<MediaCodecInfo> = MediaCodecUtil::getDecoderInfos,
) : MediaCodecSelector {
    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean,
    ): List<MediaCodecInfo> {
        val all = lookup(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        if (!MimeTypes.isVideo(mimeType)) return all
        val hardware = all.filter { !it.softwareOnly }
        // 真机 arm64 全路径锁定硬解；无硬解器的纯 JVM/Robolectric 测试环境保留安全兜底（mode=3 严格返回空）。
        return if (hardware.isNotEmpty() || mode == 3) hardware else all
    }
}
