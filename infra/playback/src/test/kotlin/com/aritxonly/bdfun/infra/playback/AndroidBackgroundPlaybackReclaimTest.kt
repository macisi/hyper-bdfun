package com.aritxonly.bdfun.infra.playback

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.aritxonly.bdfun.core.application.BackgroundQueueLoader
import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.ListenSessionModeState
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSessionStateHolder
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.nextHandedOffStateForSkippedTrack
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.PlaybackSettings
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
    @Test fun reclaimMatchingBvidRestoresInPlaceModeAndSourceStateWithoutReleasingPlayer() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context)
        val session = PlaybackSessionStateHolder(scope)
        val background = AndroidBackgroundPlayback(
            session = session,
            queue = BackgroundQueueLoader(noopProxy(), noopProxy()),
            ports = testPorts(),
            notifications = coordinator,
        )
        val controller = RecordingController()
        val expectedSelection = ListenListSelection.NativeCollection("ugc:42", "合集")
        session.setListenListSelection(expectedSelection)
        background.continuation.syncForegroundMode(
            ListenSessionModeState(
                bvid = "BV1XQCnzgEC6",
                cid = 123L,
                audioOnly = true,
                loopMode = 1,
                autoPlayNext = false,
                audioSingleTrackPlay = true,
                audioAutoPlayOverride = true,
                speed = 1.25f,
            ),
        )
        val saved = HandedOffPlaybackState(
            bvid = "BV1XQCnzgEC6",
            mediaKey = "BV1XQCnzgEC6:123",
            videoUrl = "https://example.com/v.m4s",
            audioUrl = "https://example.com/a.m4s",
            audioPreference = PlaybackAudioPreference.Standard,
            audioFallbackActive = true,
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
            assertEquals(expectedSelection, session.state.value.listenListSelection)
            val restoredMode = background.continuation.openForegroundSession("BV1XQCnzgEC6", 123L, reclaimed = true)
            assertTrue(restoredMode.audioOnly)
            assertFalse(restoredMode.autoPlayNext)
            assertTrue(restoredMode.audioSingleTrackPlay)
            assertTrue(restoredMode.audioAutoPlayOverride)
            assertEquals(1, restoredMode.loopMode)
            assertEquals(1.25f, restoredMode.speed)
            assertFalse(background.detached)
            assertTrue(background.active)
            assertFalse(controller.released)
            assertEquals(listOf(Triple(true, false, false)), controller.audioModeCalls)
        } finally {
            background.stopDetached()
            coordinator.close()
            scope.cancel()
        }
    }

    @Test fun nextHandedOffStateForSkippedTrackSwitchesMediaSourceAndResetsFallback() {
        val prev = HandedOffPlaybackState(
            bvid = "BV1OLD0000000",
            mediaKey = "BV1OLD0000000:1",
            videoUrl = "https://example.com/old-v.m4s",
            audioUrl = "https://example.com/old-a.m4s",
            audioPreference = PlaybackAudioPreference.HiRes,
            audioFallbackActive = true,
        )
        val next = nextHandedOffStateForSkippedTrack(
            prev, "BV1NEW0000000", 42L, "https://example.com/new-a.m4s",
        )
        assertEquals("BV1NEW0000000", next.bvid)
        assertEquals("BV1NEW0000000:42", next.mediaKey)
        assertNull(next.videoUrl)
        assertEquals("https://example.com/new-a.m4s", next.audioUrl)
        assertEquals(PlaybackAudioPreference.HiRes, next.audioPreference)
        assertFalse(next.audioFallbackActive)
    }

    @Test fun adoptWithoutStateClearsPreviousHandedOffStateOnStop() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context)
        val session = PlaybackSessionStateHolder(scope)
        val background = AndroidBackgroundPlayback(
            session = session,
            queue = BackgroundQueueLoader(noopProxy(), noopProxy()),
            ports = testPorts(),
            notifications = coordinator,
        )
        val controller = RecordingController()
        try {
            background.adopt(controller, context, HandedOffPlaybackState(bvid = "BV1MATCH"))
            assertTrue(background.matchesDetachedVideo("BV1MATCH"))
            background.stopDetached()
            assertFalse(background.matchesDetachedVideo("BV1MATCH"))
            assertNull(background.reclaim("BV1MATCH"))
        } finally {
            coordinator.close()
            scope.cancel()
        }
    }

    @Test fun endedDetachedPlaybackDoesNotBusySpinRefresh() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context)
        val session = PlaybackSessionStateHolder(scope)
        val background = AndroidBackgroundPlayback(
            session = session,
            queue = BackgroundQueueLoader(noopProxy(), noopProxy()),
            ports = testPorts(),
            notifications = coordinator,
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
            background.adopt(controller, context, HandedOffPlaybackState(bvid = "BV1ENDTEST00"))
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            // 旧实现会在 ended=true 时死循环调用 refresh()；新实现应自然挂起，仅在 adopt 日志采样时调用 1 次。
            assertTrue("Expected bounded refresh calls, got ${controller.refreshCalls}", controller.refreshCalls <= 2)
        } finally {
            background.stopDetached()
            coordinator.close()
            scope.cancel()
        }
    }

    @Test fun foregroundDetachDuringAudioOnlyTrackSwitchPreservesOverrideAndNewSessionMode() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context)
        val session = PlaybackSessionStateHolder(scope)
        val background = AndroidBackgroundPlayback(
            session = session,
            queue = BackgroundQueueLoader(noopProxy(), noopProxy()),
            ports = testPorts(),
            notifications = coordinator,
        )
        val dummyActions = noopProxy<com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment.Actions>()
        val controllerA = RecordingController()
        val controllerB = RecordingController()
        try {
            // 场景 A：A 先 detach，B 再 openForegroundSession
            background.continuation.openForegroundSession("BV_A", 101L, fallbackInitialAudioOnly = { true })
            background.attach("tokenA", controllerA, dummyActions)
            background.continuation.syncForegroundMode(
                ListenSessionModeState(
                    bvid = "BV_A", cid = 101L, audioOnly = true, loopMode = 2,
                    autoPlayNext = false, audioAutoPlayOverride = true, speed = 1.25f,
                ),
                controllerA,
            )
            session.setListenListSelection(ListenListSelection.SourceQueue(9L))
            session.requestNextEntryAudioOnly()
            background.detach("tokenA")

            val modeB = background.continuation.openForegroundSession("BV_B", 202L)
            assertTrue(modeB.audioOnly)
            assertTrue(modeB.audioAutoPlayOverride)
            assertEquals(ListenListSelection.SourceQueue(9L), session.state.value.listenListSelection)

            // 场景 B：C 先在 onCreate 调用 openForegroundSession，B 的滞后 detach 不得清空 C
            background.attach("tokenB", controllerB, dummyActions)
            session.requestNextEntryAudioOnly()
            val modeC = background.continuation.openForegroundSession("BV_C", 303L)
            assertEquals("BV_C", modeC.bvid)
            assertTrue(modeC.audioAutoPlayOverride)
            background.detach("tokenB")
            assertEquals("BV_C", background.continuation.modeState.value.bvid)
            assertTrue(background.continuation.modeState.value.audioAutoPlayOverride)
            assertEquals(ListenListSelection.SourceQueue(9L), session.state.value.listenListSelection)
        } finally {
            coordinator.close()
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
