@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.decoder.flac.LibflacAudioRenderer
import androidx.media3.exoplayer.ExoPlaybackException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class Media3DashAudioFallbackTest {
    private val aac = """<Representation id="audio" codecs="mp4a.40.2"/>"""
    private val flac = """<Representation id="flac-30251" codecs="fLaC"/>"""
    private val dolby = """<Representation id="dolby-30250" codecs="ec-3"/>"""

    @Test
    fun flacInitAndDecodeErrorsAllowOneRetryWithinTheSameDashManifest() {
        for (code in listOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
        )) {
            val error = rendererError(LibflacAudioRenderer.NAME, code)
            assertTrue(isFlacDecoderError(error))
            assertTrue(shouldFallbackDashAudio(aac + flac, false, error.errorCodeName, isFlacDecoderError(error)))
            assertFalse(shouldFallbackDashAudio(aac + flac, true, error.errorCodeName, isFlacDecoderError(error)))
            assertFalse(shouldFallbackDashAudio(flac, false, error.errorCodeName, isFlacDecoderError(error)))
            assertFalse(shouldFallbackDashAudio(null, false, error.errorCodeName, isFlacDecoderError(error)))
        }
    }

    @Test
    fun unrelatedDecoderErrorsDoNotTriggerAudioFallbackAndExistingRuntimeRecoveryStillApplies() {
        val videoFailure = rendererError("MediaCodecVideoRenderer", PlaybackException.ERROR_CODE_DECODING_FAILED)
        assertFalse(isFlacDecoderError(videoFailure))
        assertFalse(shouldFallbackDashAudio(aac + flac, false, videoFailure.errorCodeName, false))
        assertTrue(shouldFallbackDashAudio(aac + flac, false, "ERROR_CODE_TIMEOUT", false))
        assertTrue(shouldFallbackDashAudio(aac + dolby, false, "ERROR_CODE_AUDIO_TRACK_WRITE_FAILED", false))
        assertFalse(shouldFallbackDashAudio(aac, false, "ERROR_CODE_TIMEOUT", false))
    }

    private fun rendererError(name: String, code: Int) = ExoPlaybackException.createForRenderer(
        IllegalStateException(), name, 0, null, C.FORMAT_HANDLED, false, code,
    )
}
