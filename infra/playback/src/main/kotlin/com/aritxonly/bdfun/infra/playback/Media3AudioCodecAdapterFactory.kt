@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.DefaultMediaCodecAdapterFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.SynchronousMediaCodecAdapter
import java.io.IOException

/**
 * 视频 MediaCodec 保留异步队列以维持零拷贝硬解吞吐。
 * 平台音频 MediaCodec 保留已验证的同步路径，FLAC 扩展由渲染工厂优先选择。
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
