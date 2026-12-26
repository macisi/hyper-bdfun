@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Timeline
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.decoder.flac.FlacLibrary
import androidx.media3.decoder.flac.LibflacAudioRenderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.video.VideoRendererEventListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class FlacAudioSelectionTest {
    @Test
    fun selectorPrefersLibflacForFlacAndUsesMediaCodecForAacAndDolby() {
        // JVM 不加载 Android ELF，只有 native 可用性的检查设为成功。
        FlacLibrary.setLibraries()
        val context = RuntimeEnvironment.getApplication()
        val factory = TeakAudioRenderersFactory(context, loudnessEq = false)
        factory.setMediaCodecSelector { mime, _, _ ->
            listOf(MediaCodecInfo.newInstance(
                "test.decoder", mime, mime, null, false, true, false, false, false,
            ))
        }
        val renderers = factory.createRenderers(
            Handler(Looper.getMainLooper()), object : VideoRendererEventListener {},
            object : AudioRendererEventListener {}, {}, {},
        ).filter { it.trackType == C.TRACK_TYPE_AUDIO }
        assertEquals(listOf(LibflacAudioRenderer::class.java, MediaCodecAudioRenderer::class.java),
            renderers.map { it.javaClass })
        val capabilities = renderers.map { it.capabilities }.toTypedArray()
        val flac = audioGroup("flac-30251", MimeTypes.AUDIO_FLAC)
        val aac = audioGroup("audio", MimeTypes.AUDIO_AAC)
        val dolby = audioGroup("dolby-30250", MimeTypes.AUDIO_E_AC3)
        for (group in listOf(flac, aac, dolby)) {
            assertEquals(C.FORMAT_HANDLED,
                RendererCapabilities.getFormatSupport(capabilities[1].supportsFormat(group.getFormat(0))))
        }

        val selector = DefaultTrackSelector(context)
        selector.init({}, DefaultBandwidthMeter.getSingletonInstance(context))
        try {
            for ((group, renderer) in listOf(flac to 0, aac to 1, dolby to 1)) {
                selector.setParameters(selector.buildUponParameters()
                    .setOverrideForType(TrackSelectionOverride(group, 0)))
                selector.onParametersActivated(selector.parameters)
                val result = selector.selectTracks(capabilities, TrackGroupArray(flac, aac, dolby),
                    MediaPeriodId(Any()), Timeline.EMPTY)
                assertTrue("Expected ${group.id} on renderer $renderer", result.isRendererEnabled(renderer))
                assertEquals(group, result.selections[renderer]?.trackGroup)
            }
        } finally {
            selector.release()
        }
    }

    private fun audioGroup(id: String, mime: String): TrackGroup =
        TrackGroup(id, Format.Builder().setId(id).setSampleMimeType(mime).apply {
            if (mime == MimeTypes.AUDIO_FLAC) {
                val header = ByteArray(42)
                "fLaC".encodeToByteArray().copyInto(header)
                header[7] = 34
                // 48 kHz、双声道、16 bit 的 STREAMINFO。
                byteArrayOf(0x0b, 0xb8.toByte(), 0x02, 0xf0.toByte()).copyInto(header, 18)
                setInitializationData(listOf(header))
            }
        }.build())
}
