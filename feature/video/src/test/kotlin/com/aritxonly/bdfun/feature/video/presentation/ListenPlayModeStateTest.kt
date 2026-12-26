package com.aritxonly.bdfun.ui

import androidx.compose.runtime.mutableStateOf
import com.aritxonly.bdfun.core.domain.ListenPlayMode
import com.aritxonly.bdfun.core.domain.PlaybackContinuation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenPlayModeStateTest {

    private fun uiHolder(
        autoPlayNext: Boolean = true,
        loopMode: Int = 0,
        audioOnly: Boolean = true,
    ) = VideoPlayerUiStateHolder(
        initialSpeed = 1f,
        initialAutoPlayNext = autoPlayNext,
        initialLoopMode = loopMode,
        initialFullscreen = false,
        halfMoreOpen = mutableStateOf(false),
        initialAudioOnly = audioOnly,
    )

    @Test
    fun cyclingListenPlayModeKeepsVideoAutoPlayNextUntouched() {
        val ui = uiHolder(autoPlayNext = true, loopMode = 0, audioOnly = true)
        assertEquals(ListenPlayMode.Sequential, ui.currentListenPlayMode())

        assertEquals(ListenPlayMode.SinglePlay, ui.cycleListenPlayMode())
        assertTrue(ui.fsAudioSingleTrackPlay.value)
        assertTrue(ui.fsAutoPlayNext.value)

        assertEquals(ListenPlayMode.SingleLoop, ui.cycleListenPlayMode())
        assertFalse(ui.fsAudioSingleTrackPlay.value)
        assertEquals(1, ui.fsLoopMode.intValue)
        assertTrue(ui.fsAutoPlayNext.value)

        assertEquals(ListenPlayMode.ListLoop, ui.cycleListenPlayMode())
        assertEquals(2, ui.fsLoopMode.intValue)
        assertTrue(ui.fsAutoPlayNext.value)

        assertEquals(ListenPlayMode.Sequential, ui.cycleListenPlayMode())
        assertEquals(0, ui.fsLoopMode.intValue)
        assertTrue(ui.fsAutoPlayNext.value)
    }

    @Test
    fun singleTrackPlayIsScopedToAudioOnlyMode() {
        val ui = uiHolder(autoPlayNext = true, loopMode = 0, audioOnly = true)
        assertEquals(ListenPlayMode.SinglePlay, ui.cycleListenPlayMode())

        // 听视频开启单曲播放时，即使有分 P / 队列 / 合集，播完也立即停止。
        assertEquals(
            PlaybackContinuation.Stop,
            resolvePlayerContinuation(
                loopMode = ui.fsLoopMode.intValue,
                autoPlayNext = ui.fsAutoPlayNext.value,
                hasNextPage = true,
                hasNextPart = true,
                hasNextInQueue = true,
                hasCollection = true,
                queueLoading = false,
                audio = AudioContinuationInputs(
                    audioOnly = true,
                    singleTrackPlay = ui.fsAudioSingleTrackPlay.value,
                    audioAutoPlayOverride = ui.fsAudioAutoPlayOverride.value,
                ),
            ),
        )

        // 退出听视频回到正常视频播放时，不影响原有自动连播能力。
        ui.fsAudioOnly.value = false
        assertEquals(
            PlaybackContinuation.NextPage,
            resolvePlayerContinuation(
                loopMode = ui.fsLoopMode.intValue,
                autoPlayNext = ui.fsAutoPlayNext.value,
                hasNextPage = true,
                hasNextPart = true,
                hasNextInQueue = true,
                hasCollection = true,
                queueLoading = false,
                audio = AudioContinuationInputs(
                    audioOnly = ui.fsAudioOnly.value,
                    singleTrackPlay = ui.fsAudioSingleTrackPlay.value,
                    audioAutoPlayOverride = ui.fsAudioAutoPlayOverride.value,
                ),
            ),
        )
    }

    @Test
    fun audioAutoPlayOverrideDoesNotOverwriteDisabledVideoAutoPlayNext() {
        val ui = uiHolder(autoPlayNext = false, loopMode = 0, audioOnly = true)
        assertEquals(ListenPlayMode.SinglePlay, ui.currentListenPlayMode())

        assertEquals(ListenPlayMode.SingleLoop, ui.cycleListenPlayMode())
        assertEquals(ListenPlayMode.ListLoop, ui.cycleListenPlayMode())
        assertFalse(ui.fsAutoPlayNext.value)

        // 听视频内切换到列表循环时能够正常连播下一项。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            resolvePlayerContinuation(
                loopMode = ui.fsLoopMode.intValue,
                autoPlayNext = ui.fsAutoPlayNext.value,
                hasNextPage = false,
                hasNextPart = false,
                hasNextInQueue = true,
                hasCollection = false,
                queueLoading = false,
                audio = AudioContinuationInputs(
                    audioOnly = true,
                    singleTrackPlay = ui.fsAudioSingleTrackPlay.value,
                    audioAutoPlayOverride = ui.fsAudioAutoPlayOverride.value,
                ),
            ),
        )

        // 退出听视频后，视频本身的 autoPlayNext = false 保持原状。
        assertEquals(
            PlaybackContinuation.Stop,
            resolvePlayerContinuation(
                loopMode = ui.fsLoopMode.intValue,
                autoPlayNext = ui.fsAutoPlayNext.value,
                hasNextPage = false,
                hasNextPart = false,
                hasNextInQueue = true,
                hasCollection = false,
                queueLoading = false,
                audio = AudioContinuationInputs(
                    audioOnly = false,
                    singleTrackPlay = ui.fsAudioSingleTrackPlay.value,
                    audioAutoPlayOverride = ui.fsAudioAutoPlayOverride.value,
                ),
            ),
        )
    }
}
