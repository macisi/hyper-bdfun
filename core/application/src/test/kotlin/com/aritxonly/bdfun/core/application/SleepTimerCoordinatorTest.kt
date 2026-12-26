package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.SleepTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerCoordinatorTest {

    private class FakePlaybackController : PlaybackController {
        override val state = MutableStateFlow(PlaybackSnapshot(playing = true))
        val volumes = mutableListOf<Float>()
        var pauseCalls = 0
        override fun refresh(): PlaybackSnapshot = state.value
        override fun prepare(source: PlaybackSource) {}
        override fun play() { state.value = state.value.copy(playing = true) }
        override fun pause() {
            pauseCalls++
            state.value = state.value.copy(playing = false)
        }
        override fun seekTo(positionMs: Long) {}
        override fun setSpeed(speed: Float) {}
        override fun setVolume(volume: Float) { volumes += volume }
        override fun acknowledgeEnd() {}
        override fun release() {}
        override fun addListener(listener: PlaybackController.Listener) {}
        override fun removeListener(listener: PlaybackController.Listener) {}
    }

    @Test
    fun countdownFadesVolumeAndResetsToFullAfterPause() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            var now = 1_000L
            val controller = FakePlaybackController()
            val states = mutableListOf<SleepTimerState>()
            val triggered = mutableListOf<String>()
            val coordinator = SleepTimerCoordinator(
                scope = scope,
                controllerProvider = { controller },
                onStateChanged = { states += it },
                nowMs = { now },
                fadeTickMs = 10L,
            )
            coordinator.setOnTriggeredListener { triggered += it }

            coordinator.setCountdown(deadlineMs = 11_000L) // 剩余 10s，处于渐弱区间
            delay(40L)
            now = 6_000L // 剩余 5s，音量进一步降低
            delay(40L)
            now = 11_500L // 到期触发暂停与 1f 复位
            delay(50L)

            assertEquals(1, controller.pauseCalls)
            assertEquals(1f, controller.volumes.last(), 0.0001f)
            assertTrue(controller.volumes.any { it in 0.05f..0.95f })
            assertEquals(SleepTimerMode.Off, coordinator.currentState().mode)
            assertEquals(listOf("定时关闭已生效"), triggered)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun clearAndTrackEndStopPauseAndRestoreFullVolume() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val now = 1_000L
            val controller = FakePlaybackController()
            val triggered = mutableListOf<String>()
            val coordinator = SleepTimerCoordinator(
                scope = scope,
                controllerProvider = { controller },
                onStateChanged = {},
                nowMs = { now },
                fadeTickMs = 10L,
            )
            coordinator.setOnTriggeredListener { triggered += it }

            coordinator.setCountdown(deadlineMs = 9_000L)
            delay(30L)
            coordinator.clear()
            assertEquals(1f, controller.volumes.last(), 0.0001f)
            assertEquals(SleepTimerMode.Off, coordinator.currentState().mode)

            coordinator.setMode(SleepTimerMode.AfterCurrentTrack)
            assertFalse(coordinator.consumeTrackEndStop(hasNextPart = true))
            assertTrue(coordinator.consumeTrackEndStop(hasNextPart = false))
            assertEquals(1, controller.pauseCalls)
            assertEquals(1f, controller.volumes.last(), 0.0001f)
            assertEquals(SleepTimerMode.Off, coordinator.currentState().mode)
            assertEquals(listOf("已播完当前曲目，定时关闭生效"), triggered)
        } finally {
            scope.cancel()
        }
    }
}
