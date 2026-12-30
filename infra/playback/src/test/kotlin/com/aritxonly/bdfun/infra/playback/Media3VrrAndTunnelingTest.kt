@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import com.aritxonly.bdfun.core.application.PlaybackDashTrack
import com.aritxonly.bdfun.core.domain.buffering.BufferHistoryStore
import com.aritxonly.bdfun.core.domain.buffering.BufferSession
import com.aritxonly.bdfun.core.domain.buffering.WatchHistory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class Media3VrrAndTunnelingTest {
    private object EmptyBufferHistoryStore : BufferHistoryStore {
        override fun read(account: String): WatchHistory = WatchHistory()
        override fun observe(account: String, watchedMs: Long, abandoned: Boolean) = Unit
    }

    private fun createController(loudnessEq: Boolean = false, tunneled: Boolean = true) =
        Media3PlaybackController(
            context = RuntimeEnvironment.getApplication(),
            decoderMode = 0,
            buffering = BufferSession(EmptyBufferHistoryStore),
            bufferOptions = { "" to false },
            loudnessEq = loudnessEq,
            tunneledPlayback = tunneled,
        )

    @Test
    fun controllerInitializesTunnelingAndSuspendsOnSpeedBoostLoudnessOrAudioOnlyUnderSdk33() {
        val controller = createController(loudnessEq = false, tunneled = true)
        try {
            assertEquals(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF, controller.player.videoChangeFrameRateStrategy)
            assertTrue(controller.tunneledPlaybackActive)

            // 倍速切换为 3.0x 时自动暂挂硬解隧道，交由自研 WSOLA 链处理；恢复 1.0x 后重新激活。
            controller.setSpeed(3.0f)
            assertFalse(controller.tunneledPlaybackActive)
            controller.setSpeed(1.0f)
            assertTrue(controller.tunneledPlaybackActive)

            // 后台纯听视频关闭画面轨时暂挂隧道。
            controller.setVideoEnabled(false)
            assertFalse(controller.tunneledPlaybackActive)
            controller.setVideoEnabled(true)
            assertTrue(controller.tunneledPlaybackActive)

            // 用户手动关闭持久化开关。
            controller.setTunneledPlaybackEnabled(false)
            assertFalse(controller.tunneledPlaybackActive)
            controller.setTunneledPlaybackEnabled(true)
            assertTrue(controller.tunneledPlaybackActive)

            // setVideoEnabled(false) 与后台听模式不得污染 userAudioOnly：回前台后应重新开启隧道/视频轨。
            controller.setVideoEnabled(false)
            assertFalse(controller.tunneledPlaybackActive)
            controller.setBackgroundAudioOnly(true)
            assertFalse(controller.tunneledPlaybackActive)
            controller.setBackgroundAudioOnly(false)
            assertTrue(controller.tunneledPlaybackActive)
        } finally {
            controller.release()
        }

        val loudnessController = createController(loudnessEq = true, tunneled = true)
        try {
            assertFalse(loudnessController.tunneledPlaybackActive)
        } finally {
            loudnessController.release()
        }
    }

    @Test
    fun hardwareVideoCodecSelectorLocksVideoToHardwareWhileKeepingAudioDecoders() {
        val hwVideo = MediaCodecInfo.newInstance(
            "c2.qti.hevc.decoder", MimeTypes.VIDEO_H265, MimeTypes.VIDEO_H265, null,
            true, false, false, false, false,
        )
        val swVideo = MediaCodecInfo.newInstance(
            "c2.android.hevc.decoder", MimeTypes.VIDEO_H265, MimeTypes.VIDEO_H265, null,
            false, true, false, false, false,
        )
        val swAudio = MediaCodecInfo.newInstance(
            "c2.android.opus.decoder", MimeTypes.AUDIO_OPUS, MimeTypes.AUDIO_OPUS, null,
            false, true, false, false, false,
        )
        val selector = TeakHardwareVideoCodecSelector(mode = 0) { mime, _, _ ->
            if (MimeTypes.isVideo(mime)) listOf(swVideo, hwVideo) else listOf(swAudio)
        }
        assertEquals(listOf(hwVideo), selector.getDecoderInfos(MimeTypes.VIDEO_H265, false, false))
        assertEquals(listOf(swAudio), selector.getDecoderInfos(MimeTypes.AUDIO_OPUS, false, false))

        val strictNoHw = TeakHardwareVideoCodecSelector(mode = 3) { _, _, _ -> listOf(swVideo) }
        assertTrue(strictNoHw.getDecoderInfos(MimeTypes.VIDEO_H265, false, false).isEmpty())
    }

    @Test
    fun resolvesRealVideoFrameRateFromActiveFormatOrSelectedTracks() {
        val format24 = Format.Builder()
            .setId("80")
            .setSampleMimeType(MimeTypes.VIDEO_H265)
            .setFrameRate(23.976f)
            .build()
        assertEquals(23.976f, resolveMedia3VideoFrameRate(format24, Tracks.EMPTY), 0.001f)

        val unknownDirect = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build()
        val format60 = Format.Builder()
            .setId("116")
            .setSampleMimeType(MimeTypes.VIDEO_H264)
            .setFrameRate(59.94f)
            .build()
        val group = Tracks.Group(
            TrackGroup(format60),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(true),
        )
        val tracks = Tracks(listOf(group))
        assertEquals(59.94f, resolveMedia3VideoFrameRate(unknownDirect, tracks), 0.001f)
        assertEquals(0f, resolveMedia3VideoFrameRate(unknownDirect, Tracks.EMPTY), 0f)
    }

    @Test fun dashStartupChoosesTheLowestSupportedGradeWhenLowerGradesCannotDecode() {
        val videos = Tracks.Group(
            TrackGroup("video", *listOf(64, 80, 120).map { id ->
                Format.Builder().setId(id.toString()).setSampleMimeType(MimeTypes.VIDEO_H264).build()
            }.toTypedArray()),
            false,
            intArrayOf(C.FORMAT_UNSUPPORTED_SUBTYPE, C.FORMAT_HANDLED, C.FORMAT_HANDLED),
            booleanArrayOf(false, true, false),
        )
        val tracks = Tracks(listOf(videos))
        val startup = PlaybackDashTrack(64, 1280, 720, 0L)
        val manual4k = PlaybackDashTrack(120, 3840, 2160, 0L)
        assertEquals(80, findSupportedDashTrack(tracks, startup, allowSupportedFallback = true)?.id)
        assertNull(findSupportedDashTrack(tracks, startup, allowSupportedFallback = false))
        assertEquals(120, findSupportedDashTrack(tracks, manual4k, allowSupportedFallback = false)?.id)
    }
}
