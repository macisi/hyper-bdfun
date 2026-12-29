package com.aritxonly.bdfun.ui

import androidx.compose.runtime.mutableStateOf
import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerRewindSubtitleTest {

    private val zh = SubtitleTrack(id = "zh-CN", label = "中文（中国）", url = "u-zh")
    private val en = SubtitleTrack(id = "en-US", label = "English", url = "u-en")

    private fun uiHolder() = VideoPlayerUiStateHolder(
        initialSpeed = 1f,
        initialAutoPlayNext = true,
        initialLoopMode = 0,
        initialFullscreen = false,
        halfMoreOpen = mutableStateOf(false),
    )

    private fun triggerRewind(
        ui: VideoPlayerUiStateHolder,
        fromPositionMs: Long,
        toPositionMs: Long,
        selectedSubtitle: SubtitleTrack? = null,
        onSelectSubtitle: (SubtitleTrack?) -> Unit = {},
    ) = triggerRewindSubtitleIfNeeded(
        ui = ui,
        fromPositionMs = fromPositionMs,
        toPositionMs = toPositionMs,
        subtitles = listOf(zh, en),
        selectedSubtitle = selectedSubtitle,
        onSelectSubtitle = onSelectSubtitle,
    )

    @Test
    fun forwardSeekNeverTriggersRewindSubtitle() {
        val ui = uiHolder()
        var selected: SubtitleTrack? = null
        var selectionCalls = 0

        triggerRewind(ui, fromPositionMs = 20_000L, toPositionMs = 25_000L) {
            selected = it
            selectionCalls++
        }

        assertEquals(0, selectionCalls)
        assertNull(selected)
        assertNull(ui.rewindSubtitleWindow.value)
        assertFalse(ui.rewindSubtitleAutoSelected.value)
    }

    @Test
    fun backwardRewindAutoSelectsPreferredSubtitleWhenNeverTurnedOff() {
        val ui = uiHolder()
        assertTrue(ui.fsSubtitlesOn.value)
        var selected: SubtitleTrack? = null

        triggerRewind(ui, fromPositionMs = 42_000L, toPositionMs = 20_000L) { selected = it }

        assertEquals(zh, selected)
        val window = ui.rewindSubtitleWindow.value
        assertNotNull(window)
        assertEquals(20_000L, window!!.startPositionMs)
        assertEquals(42_000L, window.endPositionMs)
        assertTrue(ui.rewindSubtitleAutoSelected.value)
    }

    @Test
    fun explicitSubtitleOffBlocksRewindAutoSelection() {
        val ui = uiHolder()
        // 面板「关闭字幕」或「更多」里的字幕开关关闭后都会落到这个状态。
        ui.fsSubtitlesOn.value = false
        var selected: SubtitleTrack? = null
        var selectionCalls = 0

        triggerRewind(ui, fromPositionMs = 42_000L, toPositionMs = 20_000L) {
            selected = it
            selectionCalls++
        }

        assertEquals(0, selectionCalls)
        assertNull(selected)
        assertNull(ui.rewindSubtitleWindow.value)
        assertFalse(ui.rewindSubtitleAutoSelected.value)
    }

    @Test
    fun explicitSubtitleOffBlocksRewindOverlayEvenWhenTrackRemainsSelected() {
        val ui = uiHolder()
        // 「更多」里的字幕开关只翻显示状态，原选中轨道仍在；回退也不能把字幕层重新拉起。
        ui.fsSubtitlesOn.value = false

        triggerRewind(ui, fromPositionMs = 42_000L, toPositionMs = 20_000L, selectedSubtitle = zh)

        assertNull(ui.rewindSubtitleWindow.value)
        assertFalse(ui.rewindSubtitleAutoSelected.value)
    }

    @Test
    fun selectedSubtitleSkipsRewindWindow() {
        val ui = uiHolder()
        var selected: SubtitleTrack? = null

        triggerRewind(ui, fromPositionMs = 42_000L, toPositionMs = 20_000L, selectedSubtitle = en) {
            selected = it
        }

        assertNull(selected)
        assertNull(ui.rewindSubtitleWindow.value)
        assertFalse(ui.rewindSubtitleAutoSelected.value)
    }

    @Test
    fun reenablingSubtitlesAllowsRewindAutoSelectionAgain() {
        val ui = uiHolder()
        ui.fsSubtitlesOn.value = false
        triggerRewind(ui, fromPositionMs = 42_000L, toPositionMs = 20_000L)
        assertNull(ui.rewindSubtitleWindow.value)

        // 用户重新打开字幕开关（且未选轨）后，回退自动字幕恢复原有行为。
        ui.fsSubtitlesOn.value = true
        var selected: SubtitleTrack? = null
        triggerRewind(ui, fromPositionMs = 42_000L, toPositionMs = 20_000L) { selected = it }

        assertEquals(zh, selected)
        assertNotNull(ui.rewindSubtitleWindow.value)
        assertTrue(ui.rewindSubtitleAutoSelected.value)
    }

    @Test
    fun manualSubtitleOverrideClearsRewindWindowAndAutoSelectedFlag() {
        val ui = uiHolder()
        triggerRewind(ui, fromPositionMs = 42_000L, toPositionMs = 20_000L)
        assertNotNull(ui.rewindSubtitleWindow.value)
        assertTrue(ui.rewindSubtitleAutoSelected.value)

        clearRewindSubtitleManualOverride(ui)

        assertNull(ui.rewindSubtitleWindow.value)
        assertFalse(ui.rewindSubtitleAutoSelected.value)
    }
}
