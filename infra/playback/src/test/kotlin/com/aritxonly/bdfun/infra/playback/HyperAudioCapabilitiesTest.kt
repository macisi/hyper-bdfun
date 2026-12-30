@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.app.Service
import android.media.AudioFormat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.aritxonly.bdfun.core.application.BackgroundQueueLoader
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSessionStateHolder
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.domain.PlaybackSettings
import com.aritxonly.bdfun.core.domain.VideoPlaybackRepository
import com.aritxonly.bdfun.core.domain.VideoRepository
import com.aritxonly.bdfun.core.domain.buffering.BufferHistoryStore
import com.aritxonly.bdfun.core.domain.buffering.BufferSession
import com.aritxonly.bdfun.core.domain.buffering.WatchHistory
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HyperAudioCapabilitiesTest {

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
    fun playerBuilderConfiguresAutoSpatializationAndOffloadPreferencesApplyCleanly() {
        val context = RuntimeEnvironment.getApplication()
        val controller = createController(loudnessEq = false)
        try {
            assertEquals(C.SPATIALIZATION_BEHAVIOR_AUTO, controller.player.audioAttributes.spatializationBehavior)
            assertFalse(controller.audioOffloadActive)

            val trackSelector = DefaultTrackSelector(context)
            applyHyperAudioTrackParameters(trackSelector, offloadEnabled = true, spatialPreferred = true)
            assertEquals(
                TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED,
                trackSelector.parameters.audioOffloadPreferences.audioOffloadMode,
            )
            assertFalse(trackSelector.parameters.audioOffloadPreferences.isGaplessSupportRequired)
            assertFalse(trackSelector.parameters.audioOffloadPreferences.isSpeedChangeSupportRequired)
            assertTrue(trackSelector.parameters.constrainAudioChannelCountToDeviceCapabilities)
            assertTrue(trackSelector.parameters.allowAudioMixedChannelCountAdaptiveness)

            applyHyperAudioTrackParameters(trackSelector, offloadEnabled = false, spatialPreferred = false)
            assertEquals(
                TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED,
                trackSelector.parameters.audioOffloadPreferences.audioOffloadMode,
            )
            assertTrue(trackSelector.parameters.constrainAudioChannelCountToDeviceCapabilities)
            assertFalse(trackSelector.parameters.allowAudioMixedChannelCountAdaptiveness)
        } finally {
            controller.release()
        }
    }

    @Test
    fun backgroundAudioOnlyEnablesOffloadAt1xAndDisablesOnSpeedBoostOrLoudnessEq() {
        val controller = createController(loudnessEq = false, tunneled = true)
        try {
            assertFalse(controller.audioOffloadActive)
            assertTrue(controller.tunneledPlaybackActive)

            // 进入后台纯听：关闭视频轨并启用 1.0x AudioOffload（同时暂挂视频硬解隧道）。
            controller.setBackgroundAudioOnly(true)
            assertTrue(controller.audioOffloadActive)
            assertFalse(controller.tunneledPlaybackActive)
            assertTrue(controller.trackSelector.parameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO))

            // 切到 3.0x 倍速：立刻退出 AudioOffload 交回自研 WSOLA 链路。
            controller.setSpeed(3.0f)
            assertFalse(controller.audioOffloadActive)

            // 恢复 1.0x 原速：重新接管 AudioOffload 省电直通。
            controller.setSpeed(1.0f)
            assertTrue(controller.audioOffloadActive)

            // 退出后台纯听：恢复视频轨并关闭 AudioOffload。
            controller.setBackgroundAudioOnly(false)
            assertFalse(controller.audioOffloadActive)
            assertFalse(controller.trackSelector.parameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO))
            assertTrue(controller.tunneledPlaybackActive)
        } finally {
            controller.release()
        }

        // 开启响度均衡时，即使处于后台纯听 1.0x 也绝不走 AudioOffload，确保 LoudnessNormalizationAudioProcessor 生效。
        val loudnessController = createController(loudnessEq = true, tunneled = true)
        try {
            loudnessController.setBackgroundAudioOnly(true)
            assertFalse(loudnessController.audioOffloadActive)
        } finally {
            loudnessController.release()
        }
    }

    @Test
    fun renderersFactoryRespectsLoudnessEqForOffloadSupport() {
        val context = RuntimeEnvironment.getApplication()
        val aacFormat = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_AAC)
            .setCodecs("mp4a.40.2")
            .setChannelCount(2)
            .setSampleRate(48_000)
            .build()

        val loudnessSink = createTeakAudioSink(
            context = context,
            loudnessEq = true,
            enableFloatOutput = true,
            enableAudioTrackPlaybackParams = false,
        )
        assertEquals(AudioOffloadSupport.DEFAULT_UNSUPPORTED, loudnessSink.getFormatOffloadSupport(aacFormat))
        loudnessSink.release()

        val normalSink = createTeakAudioSink(
            context = context,
            loudnessEq = false,
            enableFloatOutput = true,
            enableAudioTrackPlaybackParams = false,
        )
        // Robolectric SDK 33 上 DefaultAudioOffloadSupportProvider 能安全返回结果不抛异常（默认无 DSP 硬件返回 unsupported）。
        normalSink.getFormatOffloadSupport(aacFormat)
        normalSink.release()
    }

    @Test
    fun spatializerMonitorHandlesSdkFallbackCallbacksTrackSignalsAndDiagnosticSummary() {
        val context = RuntimeEnvironment.getApplication()

        // SDK < 32 安全降级路径。
        val legacyState = probeSpatializerCapabilities(context, sdkInt = 31)
        assertEquals(SpatializerCapabilityState(), legacyState)

        // SDK 33 摘要生成不崩溃且包含完整字段。
        val summary = currentAudioCapabilitySummary(context)
        assertTrue(summary.contains("spatializer("))
        assertTrue(summary.contains("offload("))

        // 监听回调驱动状态刷新。
        var capturedCallback: ((SpatializerCapabilityState) -> Unit)? = null
        val fakeBridge = object : SpatializerBridge {
            var current = SpatializerCapabilityState()
            override fun readState(): SpatializerCapabilityState = current
            override fun register(onChanged: (SpatializerCapabilityState) -> Unit) {
                capturedCallback = onChanged
            }
            override fun unregister() {
                capturedCallback = null
            }
        }
        val updates = mutableListOf<SpatializerCapabilityState>()
        val monitor = HyperAudioSpatializerMonitor(context, fakeBridge) { updates += it }
        assertFalse(monitor.isAvailable)
        assertFalse(monitor.isEnabled)
        val activeState = SpatializerCapabilityState(
            isAvailable = true,
            isEnabled = true,
            isHeadTrackerAvailable = true,
            immersiveAudioLevel = 1,
            spatializedChannelMasks = listOf(AudioFormat.CHANNEL_OUT_5POINT1),
        )
        capturedCallback?.invoke(activeState)
        assertTrue(monitor.isAvailable)
        assertTrue(monitor.isEnabled)
        assertTrue(monitor.isHeadTrackerAvailable)
        assertEquals(1, monitor.immersiveAudioLevel)
        assertEquals(listOf(AudioFormat.CHANNEL_OUT_5POINT1), monitor.spatializedChannelMasks)
        assertEquals(1, updates.size)
        monitor.release()

        // 轨道空间音频特征提取：立体声 vs 5.1 多声道 vs E-AC-3 JOC。
        val stereo = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_AAC).setChannelCount(2).build()
        val surround51 = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_AAC).setChannelCount(6).build()
        val atmos = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_E_AC3_JOC).setChannelCount(2).build()

        val stereoSignal = resolveMedia3AudioSpatialSignal(stereo, Tracks.EMPTY)
        assertEquals(2, stereoSignal.channelCount)
        assertFalse(stereoSignal.explicitSpatialTrack)

        val surroundTracks = Tracks(
            listOf(
                Tracks.Group(
                    TrackGroup(surround51),
                    false,
                    intArrayOf(C.FORMAT_HANDLED),
                    booleanArrayOf(true),
                ),
            ),
        )
        val surroundSignal = resolveMedia3AudioSpatialSignal(null, surroundTracks)
        assertEquals(6, surroundSignal.channelCount)
        assertFalse(surroundSignal.explicitSpatialTrack)

        val atmosSignal = resolveMedia3AudioSpatialSignal(atmos, Tracks.EMPTY)
        assertTrue(atmosSignal.explicitSpatialTrack)

        // 控制器联动 Spatializer 与 5.1 声道偏好。
        val controller = createController(loudnessEq = false)
        try {
            assertFalse(controller.spatialAudioPreferred)
            controller.spatializerMonitor.overrideStateForTest(activeState)
            assertFalse(controller.spatialAudioPreferred)
            val spatial51Signal = resolveMedia3AudioSpatialSignal(surround51, Tracks.EMPTY)
            assertEquals(6, spatial51Signal.channelCount)
            assertTrue(
                syncHyperAudioPolicy(
                    controller.trackSelector,
                    activeState,
                    surround51,
                    Tracks.EMPTY,
                    audioOnlyBackground = false,
                    speed = 1.0f,
                    loudnessEq = false,
                ),
            )
            assertTrue(controller.trackSelector.parameters.allowAudioMixedChannelCountAdaptiveness)
        } finally {
            controller.release()
        }
    }

    @Test
    fun androidBackgroundPlaybackAdoptSignalsBackgroundAudioOnly() {
        val context = RuntimeEnvironment.getApplication()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val recordedCalls = mutableListOf<Boolean>()
        val fakeController = object : PlaybackController {
            override val state = MutableStateFlow(PlaybackSnapshot(playing = true, phase = PlaybackPhase.Ready))
            override fun refresh(): PlaybackSnapshot = state.value
            override fun prepare(source: PlaybackSource) = Unit
            override fun play() = Unit
            override fun pause() = Unit
            override fun seekTo(positionMs: Long) = Unit
            override fun setSpeed(speed: Float) = Unit
            override fun setBackgroundAudioOnly(enabled: Boolean) {
                recordedCalls += enabled
            }
            override fun acknowledgeEnd() = Unit
            override fun release() = Unit
            override fun addListener(listener: PlaybackController.Listener) = Unit
            override fun removeListener(listener: PlaybackController.Listener) = Unit
        }
        val emptyVideoRepo = Proxy.newProxyInstance(
            VideoRepository::class.java.classLoader,
            arrayOf(VideoRepository::class.java),
        ) { _, _, _ -> error("unused") } as VideoRepository
        val emptyPlaybackRepo = Proxy.newProxyInstance(
            VideoPlaybackRepository::class.java.classLoader,
            arrayOf(VideoPlaybackRepository::class.java),
        ) { _, _, _ -> error("unused") } as VideoPlaybackRepository
        val dummySettings = Proxy.newProxyInstance(
            PlaybackSettings::class.java.classLoader,
            arrayOf(PlaybackSettings::class.java),
        ) { _, method, _ ->
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Float::class.javaPrimitiveType -> 1.0f
                Long::class.javaPrimitiveType -> 0L
                String::class.java -> ""
                else -> null
            }
        } as PlaybackSettings
        val session = PlaybackSessionStateHolder(scope)
        val queue = BackgroundQueueLoader(emptyVideoRepo, emptyPlaybackRepo)
        val ports = BackgroundPlaybackPlatformPorts(
            serviceClass = DummyService::class.java,
            startAction = PlaybackForegroundService.ACTION_START,
            settings = { dummySettings },
            userAgent = "bdFun-Test",
            debug = false,
            debugLog = { _, _ -> },
            trace = { _, _ -> },
        )
        val coordinator = PlaybackMediaNotificationCoordinator(context)
        val background = AndroidBackgroundPlayback(session, queue, ports, notifications = coordinator)
        try {
            background.adopt(fakeController, context)
            assertEquals(listOf(true), recordedCalls)
            assertTrue(background.detached)
        } finally {
            background.stopDetached()
            coordinator.close()
            scope.cancel()
        }
    }

    private class DummyService : Service() {
        override fun onBind(intent: android.content.Intent?) = null
    }
}
