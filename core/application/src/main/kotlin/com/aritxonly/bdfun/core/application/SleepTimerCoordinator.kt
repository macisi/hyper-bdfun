package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.SLEEP_TIMER_FADE_OUT_MS
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.SleepTimerState
import com.aritxonly.bdfun.core.domain.resolveSleepTimerFadeVolume
import com.aritxonly.bdfun.core.domain.shouldStopAfterPlaybackEnded
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 进程级定时关闭协调器：挂在跨页面作用域上，退到后台唱片后依然准时生效，
 * 到期前 15 秒按余弦曲线平滑渐弱音量，暂停后立即复位至 1.0f 避免下次起播无声。
 */
class SleepTimerCoordinator(
    private val scope: CoroutineScope,
    private val controllerProvider: () -> PlaybackController?,
    private val onStateChanged: (SleepTimerState) -> Unit,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val fadeTickMs: Long = 150L,
) {
    private var state = SleepTimerState()
    private var job: Job? = null
    private var onTriggered: ((String) -> Unit)? = null

    fun setOnTriggeredListener(listener: ((String) -> Unit)?) {
        onTriggered = listener
    }

    fun currentState(): SleepTimerState = state

    fun setCountdown(deadlineMs: Long) {
        if (deadlineMs <= nowMs()) {
            clear()
            return
        }
        applyState(SleepTimerState(SleepTimerMode.Countdown, deadlineMs))
    }

    fun setMode(mode: SleepTimerMode, deadlineMs: Long = 0L) {
        when (mode) {
            SleepTimerMode.Off -> clear()
            SleepTimerMode.Countdown -> setCountdown(deadlineMs)
            SleepTimerMode.AfterCurrentTrack, SleepTimerMode.AfterCurrentPart ->
                applyState(SleepTimerState(mode, 0L))
        }
    }

    fun clear() {
        job?.cancel()
        job = null
        controllerProvider()?.setVolume(1f)
        state = SleepTimerState()
        onStateChanged(state)
    }

    /** 曲目播完回调：若处于「播完当前这首/当前分 P」模式且满足条件则停播并清除定时。 */
    fun consumeTrackEndStop(hasNextPart: Boolean): Boolean {
        if (!shouldStopAfterPlaybackEnded(state, hasNextPart)) return false
        val message = if (state.mode == SleepTimerMode.AfterCurrentPart) {
            "已播完当前分 P，定时关闭生效"
        } else {
            "已播完当前曲目，定时关闭生效"
        }
        job?.cancel()
        job = null
        controllerProvider()?.let { ctrl ->
            ctrl.pause()
            ctrl.setVolume(1f)
        }
        state = SleepTimerState()
        onStateChanged(state)
        onTriggered?.invoke(message)
        return true
    }

    private fun applyState(next: SleepTimerState) {
        job?.cancel()
        job = null
        controllerProvider()?.setVolume(1f)
        state = next
        onStateChanged(next)
        if (next.mode == SleepTimerMode.Countdown) {
            launchCountdownLoop(next.deadlineMs)
        }
    }

    private fun launchCountdownLoop(deadlineMs: Long) {
        job = scope.launch {
            while (isActive) {
                val left = deadlineMs - nowMs()
                if (left <= 0L) {
                    finishCountdownTriggered()
                    break
                }
                if (left > SLEEP_TIMER_FADE_OUT_MS) {
                    controllerProvider()?.setVolume(1f)
                    delay((left - SLEEP_TIMER_FADE_OUT_MS).coerceAtMost(30_000L))
                } else {
                    val gain = resolveSleepTimerFadeVolume(left, SLEEP_TIMER_FADE_OUT_MS)
                    controllerProvider()?.setVolume(gain)
                    delay(left.coerceAtMost(fadeTickMs))
                }
            }
        }
    }

    private fun finishCountdownTriggered() {
        controllerProvider()?.let { ctrl ->
            ctrl.setVolume(0f)
            ctrl.pause()
            ctrl.setVolume(1f)
        }
        job = null
        state = SleepTimerState()
        onStateChanged(state)
        onTriggered?.invoke("定时关闭已生效")
    }
}
