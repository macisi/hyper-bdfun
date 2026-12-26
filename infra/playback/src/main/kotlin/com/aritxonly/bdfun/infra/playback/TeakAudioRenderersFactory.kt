@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.os.Handler
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.decoder.flac.LibflacAudioRenderer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioOffloadSupportProvider
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.aritxonly.bdfun.infra.playback.tempo.TempoAudioProcessor
import com.aritxonly.bdfun.infra.playback.tempo.TempoAudioProcessorChain

/**
 * 全局音频渲染工厂：倍速走自研 WSOLA，响度均衡按开关挂在它前面，未开响度均衡时接入硬件音频直通能力探测。
 *
 * 这里用 [TempoAudioProcessorChain] 顶掉 `DefaultAudioSink` 默认链（默认链里是 Sonic）：
 * - Sonic 只吃 PCM16，2x 以上金属感明显，且每次改速都会被 flush 重建；
 * - 自研链全程 float、改速不重建，倍速时音色与 mpv 的 scaletempo2 同一档。
 *
 * Media3 1.11.2 `DefaultAudioSink` 协同机制：
 * - `AudioProcessorChain` 仅在输出 PCM（`audio/raw`）时参与 `AudioProcessingPipeline`；
 * - 当 `TrackSelector` 配置 `AUDIO_OFFLOAD_MODE_ENABLED` 且本工厂挂载的 `DefaultAudioOffloadSupportProvider`
 *   返回 `isFormatSupported = true` 时，编码音频直接走 DSP 硬件直通 `AudioTrack`，不经过 PCM 处理链；
 * - 一旦开启 `loudnessEq` 或退出 1.0x 纯听，`TrackSelector` 切换为 `AUDIO_OFFLOAD_MODE_DISABLED`（且开启
 *   `loudnessEq` 时本工厂直接返回 `DEFAULT_UNSUPPORTED` 兜底），保证响度均衡与 WSOLA 倍速零妥协。
 *
 * 注意：一旦换了 chain，默认链里的 SilenceSkipping 也不再参与，静音跳过恒为关闭；
 * 播放器侧即使调用 `setSkipSilenceEnabled(true)` 也不会生效，这是刻意的取舍。
 */
internal class TeakAudioRenderersFactory(
    context: Context,
    private val loudnessEq: Boolean,
) : DefaultRenderersFactory(context) {
    private val codecAdapterFactory = VideoOnlyAsyncCodecAdapterFactory(context)

    override fun getCodecAdapterFactory() = codecAdapterFactory

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        // 两个渲染器共用同一个 sink。Media3 对相同支持度按顺序选，libFLAC 只声明 audio/flac。
        out.add(LibflacAudioRenderer(eventHandler, eventListener, audioSink))
        super.buildAudioRenderers(
            context, EXTENSION_RENDERER_MODE_OFF, mediaCodecSelector, enableDecoderFallback,
            audioSink, eventHandler, eventListener, out,
        )
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink = createTeakAudioSink(
        context = context,
        loudnessEq = loudnessEq,
        enableFloatOutput = enableFloatOutput,
        enableAudioTrackPlaybackParams = enableAudioTrackPlaybackParams,
    )
}

internal fun createTeakAudioSink(
    context: Context,
    loudnessEq: Boolean,
    enableFloatOutput: Boolean,
    enableAudioTrackPlaybackParams: Boolean,
): AudioSink {
    // 处理器在每次建 sink 时新建：同一个实例不能同时接到两条音频链上。
    val tempoProcessor = TempoAudioProcessor()
    val processors: Array<AudioProcessor> = if (loudnessEq) {
        arrayOf(LoudnessNormalizationAudioProcessor(), tempoProcessor)
    } else {
        arrayOf(tempoProcessor)
    }
    val offloadSupportProvider = if (loudnessEq) {
        DefaultAudioSink.AudioOffloadSupportProvider { _, _ -> AudioOffloadSupport.DEFAULT_UNSUPPORTED }
    } else {
        DefaultAudioOffloadSupportProvider(context)
    }
    return DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .setAudioProcessorChain(TempoAudioProcessorChain(processors, tempoProcessor))
        .setAudioOffloadSupportProvider(offloadSupportProvider)
        .build()
}
