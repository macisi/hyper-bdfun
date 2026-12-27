package com.aritxonly.bdfun.infra.playback

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.aritxonly.bdfun.core.application.BackgroundQueueLoader
import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSessionStateHolder
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.PlaybackSettings
import com.aritxonly.bdfun.core.domain.VideoPlaybackRepository
import com.aritxonly.bdfun.core.domain.VideoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class AndroidBackgroundPlaybackReclaimTest {
    @Test fun reclaimMatchingBvidRestoresHandedOffStateWithoutReleasingPlayer() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        val session = PlaybackSessionStateHolder(scope)
        val background = AndroidBackgroundPlayback(
            session = session,
            queue = BackgroundQueueLoader(noopProxy(), noopProxy()),
            ports = testPorts(),
        )
        val controller = RecordingController()
        val saved = HandedOffPlaybackState(
            bvid = "BV1XQCnzgEC6",
            mediaKey = "BV1XQCnzgEC6:123",
            videoUrl = "https://example.com/v.m4s",
            audioUrl = "https://example.com/a.m4s",
            audioOnly = true,
            singleTrackPlay = true,
            loopMode = 1,
            speed = 1.25f,
            audioPreference = PlaybackAudioPreference.Standard,
            audioFallbackActive = true,
            audioAutoPlayOverride = true,
            listenListSelection = ListenListSelection.NativeCollection("ugc:42", "合集"),
        )
        try {
            background.adopt(controller, context, saved)
            assertTrue(background.detached)
            assertTrue(background.matchesDetachedVideo("BV1XQCnzgEC6"))
            assertFalse(background.matchesDetachedVideo("BV1OTHER0000"))

            assertNull(background.reclaim("BV1OTHER0000"))
            assertTrue(background.detached)

            val reclaimed = background.reclaim("BV1XQCnzgEC6")
            assertNotNull(reclaimed)
            assertSame(controller, reclaimed!!.controller)
            assertEquals(saved, reclaimed.state)
            assertFalse(background.detached)
            assertTrue(background.active)
            assertFalse(controller.released)
            assertEquals(listOf(Triple(true, false, false)), controller.audioModeCalls)
        } finally {
            background.stopDetached()
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            scope.cancel()
        }
    }

    @Test fun nextHandedOffStateForSkippedTrackSwitchesBvidAndPreservesAudioMode() {
        val prev = HandedOffPlaybackState(
            bvid = "BV1OLD0000000",
            mediaKey = "BV1OLD0000000:1",
            videoUrl = "https://example.com/old-v.m4s",
            audioUrl = "https://example.com/old-a.m4s",
            audioOnly = false,
            singleTrackPlay = true,
            loopMode = 2,
            speed = 1.5f,
            audioPreference = PlaybackAudioPreference.HiRes,
            audioFallbackActive = true,
            audioAutoPlayOverride = true,
            listenListSelection = ListenListSelection.SourceQueue(queueGeneration = 7L),
        )
        val next = com.aritxonly.bdfun.core.application.nextHandedOffStateForSkippedTrack(
            prev, "BV1NEW0000000", 42L, "https://example.com/new-a.m4s",
        )
        assertEquals("BV1NEW0000000", next.bvid)
        assertEquals("BV1NEW0000000:42", next.mediaKey)
        assertNull(next.videoUrl)
        assertEquals("https://example.com/new-a.m4s", next.audioUrl)
        assertTrue(next.audioOnly)
        assertTrue(next.singleTrackPlay)
        assertEquals(2, next.loopMode)
        assertEquals(1.5f, next.speed)
        assertEquals(PlaybackAudioPreference.HiRes, next.audioPreference)
        assertFalse(next.audioFallbackActive)
        assertTrue(next.audioAutoPlayOverride)
        assertEquals(ListenListSelection.SourceQueue(queueGeneration = 7L), next.listenListSelection)
    }

    @Test fun adoptWithoutStateClearsPreviousHandedOffStateOnStop() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        val session = PlaybackSessionStateHolder(scope)
        val background = AndroidBackgroundPlayback(
            session = session,
            queue = BackgroundQueueLoader(noopProxy(), noopProxy()),
            ports = testPorts(),
        )
        val controller = RecordingController()
        try {
            background.adopt(controller, context, HandedOffPlaybackState(bvid = "BV1MATCH", audioOnly = true))
            assertTrue(background.matchesDetachedVideo("BV1MATCH"))
            background.stopDetached()
            assertFalse(background.matchesDetachedVideo("BV1MATCH"))
            assertNull(background.reclaim("BV1MATCH"))
        } finally {
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            scope.cancel()
        }
    }

    @Test fun endedDetachedPlaybackDoesNotBusySpinRefresh() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        val session = PlaybackSessionStateHolder(scope)
        val background = AndroidBackgroundPlayback(
            session = session,
            queue = BackgroundQueueLoader(noopProxy(), noopProxy()),
            ports = testPorts(),
        )
        val controller = RecordingController().apply {
            state.value = PlaybackSnapshot(
                phase = PlaybackPhase.Ended,
                ready = true,
                playing = false,
                playWhenReady = false,
                ended = true,
                durationMs = 60_000L,
            )
        }
        try {
            background.adopt(controller, context, HandedOffPlaybackState(bvid = "BV1ENDTEST00", audioOnly = true))
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            // 旧实现会在 ended=true 时死循环调用 refresh()；新实现应自然挂起，仅在 adopt 日志采样时调用 1 次。
            assertTrue("Expected bounded refresh calls, got ${controller.refreshCalls}", controller.refreshCalls <= 2)
        } finally {
            background.stopDetached()
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            scope.cancel()
        }
    }

    private fun testPorts() = BackgroundPlaybackPlatformPorts(
        serviceClass = DummyService::class.java,
        startAction = PlaybackForegroundService.ACTION_START,
        settings = { noopProxy<PlaybackSettings>() },
        userAgent = "test-ua",
        debug = false,
        debugLog = { _, _ -> },
        trace = { _, _ -> },
    )

    private inline fun <reified T> noopProxy(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                Float::class.javaPrimitiveType -> 1f
                String::class.java -> ""
                else -> null
            }
        } as T

    class DummyService : Service() {
        override fun onBind(intent: Intent?): IBinder? = null
    }

    private class RecordingController : PlaybackController {
        override val state = MutableStateFlow(
            PlaybackSnapshot(phase = PlaybackPhase.Ready, ready = true, playing = true, playWhenReady = true, durationMs = 60_000L),
        )
        var released = false
        var refreshCalls = 0
        val audioModeCalls = mutableListOf<Triple<Boolean, Boolean, Boolean>>()
        override fun refresh(): PlaybackSnapshot {
            refreshCalls++
            return state.value
        }
        override fun prepare(source: PlaybackSource) = Unit
        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun setSpeed(speed: Float) = Unit
        override fun setAudioModeState(userAudioOnly: Boolean, appInBackground: Boolean, inPip: Boolean) {
            audioModeCalls += Triple(userAudioOnly, appInBackground, inPip)
        }
        override fun acknowledgeEnd() = Unit
        override fun release() { released = true }
        override fun addListener(listener: PlaybackController.Listener) = Unit
        override fun removeListener(listener: PlaybackController.Listener) = Unit
    }
}
