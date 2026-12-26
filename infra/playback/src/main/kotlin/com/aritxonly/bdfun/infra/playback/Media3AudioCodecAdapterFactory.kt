@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.DefaultMediaCodecAdapterFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.SynchronousMediaCodecAdapter
import java.io.IOException

/**
 * 仅对视频解码器启用异步队列（保障零拷贝硬解吞吐），音频解码器使用同步适配器：
 * 规避 HyperOS 4 / Android 17 上 `AsynchronousMediaCodecAdapter.useBuffer` 与
 * `DefaultAudioSink.handleBuffer`（`buffer == inputBuffer`）对 Hi-Res FLAC 等大帧音轨的引用竞态。
 */
internal class VideoOnlyAsyncCodecAdapterFactory(
    context: Context,
) : MediaCodecAdapter.Factory {
    private val asyncFactory = DefaultMediaCodecAdapterFactory(context.applicationContext)
        .forceEnableAsynchronous()
    private val syncFactory = SynchronousMediaCodecAdapter.Factory()

    @Throws(IOException::class)
    override fun createAdapter(configuration: MediaCodecAdapter.Configuration): MediaCodecAdapter {
        val isAudio = MimeTypes.isAudio(configuration.format.sampleMimeType)
        return if (isAudio) syncFactory.createAdapter(configuration)
        else asyncFactory.createAdapter(configuration)
    }
}

internal fun hasNonStandardDashAudio(manifest: String?): Boolean =
    !manifest.isNullOrBlank() && (
        manifest.contains("<Representation id=\"flac-") ||
            manifest.contains("<Representation id=\"dolby-")
        )

internal fun isAudioRuntimeFallbackError(errorCodeName: String): Boolean =
    errorCodeName == "ERROR_CODE_FAILED_RUNTIME_CHECK" ||
        errorCodeName == "ERROR_CODE_AUDIO_TRACK_INIT_FAILED" ||
        errorCodeName == "ERROR_CODE_AUDIO_TRACK_WRITE_FAILED" ||
        errorCodeName == "ERROR_CODE_TIMEOUT"
