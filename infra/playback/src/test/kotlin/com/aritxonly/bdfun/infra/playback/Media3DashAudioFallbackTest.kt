package com.aritxonly.bdfun.infra.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Media3DashAudioFallbackTest {
    private val manifestWithFlacAndDolby = """
        <?xml version="1.0" encoding="UTF-8"?>
        <MPD xmlns="urn:mpeg:dash:schema:mpd:2011">
          <Period>
            <AdaptationSet contentType="video" mimeType="video/mp4">
              <Representation id="120" width="3840" height="2160">
                <BaseURL>https://example.com/v120.m4s</BaseURL>
              </Representation>
            </AdaptationSet>
            <AdaptationSet contentType="audio" mimeType="audio/mp4">
              <Representation id="audio" bandwidth="128000" codecs="mp4a.40.2">
                <BaseURL>https://example.com/aac.m4s</BaseURL>
              </Representation>
            </AdaptationSet>
            <AdaptationSet contentType="audio" mimeType="audio/mp4">
              <Representation id="dolby-30250" bandwidth="384000" codecs="ec-3">
                <BaseURL>https://example.com/dolby.m4s</BaseURL>
              </Representation>
            </AdaptationSet>
            <AdaptationSet contentType="audio" mimeType="audio/mp4">
              <Representation id="flac-30251" bandwidth="900000" codecs="fLaC">
                <BaseURL>https://example.com/flac.m4s</BaseURL>
              </Representation>
            </AdaptationSet>
          </Period>
        </MPD>
    """.trimIndent()

    @Test fun fallsBackOnDecoderInitAndDecodingErrors() {
        assertTrue(shouldFallbackDashAudio(manifestWithFlacAndDolby, false, "ERROR_CODE_DECODER_INIT_FAILED", false))
        assertTrue(shouldFallbackDashAudio(manifestWithFlacAndDolby, false, "ERROR_CODE_DECODING_FAILED", false))
        assertTrue(shouldFallbackDashAudio(manifestWithFlacAndDolby, false, "ERROR_CODE_TIMEOUT", false))
        assertFalse(shouldFallbackDashAudio(manifestWithFlacAndDolby, true, "ERROR_CODE_DECODING_FAILED", false))
    }

    @Test fun stripsFlacAndDolbyAdaptationSetsWhileKeepingVideoAndStandardAudio() {
        val stripped = stripNonStandardDashAudio(manifestWithFlacAndDolby)
        assertTrue(stripped.contains("""id="120""""))
        assertTrue(stripped.contains("""id="audio""""))
        assertFalse(stripped.contains("""id="flac-30251""""))
        assertFalse(stripped.contains("""id="dolby-30250""""))
        assertFalse(shouldFallbackDashAudio(stripped, false, "ERROR_CODE_FAILED_RUNTIME_CHECK", true))
    }
}
