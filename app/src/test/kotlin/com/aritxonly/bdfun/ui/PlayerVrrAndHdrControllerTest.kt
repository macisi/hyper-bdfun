package com.aritxonly.bdfun.ui

import androidx.compose.runtime.mutableStateOf
import com.aritxonly.bdfun.core.application.PlaybackDynamicRange
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.resolveEffectiveVideoOutputMode
import com.aritxonly.bdfun.core.domain.danmakuHighRefresh
import com.aritxonly.bdfun.feature.settings.application.MemorySettingsPreferences
import com.aritxonly.bdfun.feature.settings.application.SettingsStateHolder
import com.aritxonly.bdfun.feature.settings.application.TestHistoryCodec
import com.aritxonly.bdfun.feature.settings.application.normalizeHardwareDecoderMode
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test

class PlayerVrrAndHdrControllerTest {
    @Test
    fun playerControlsOpenTracksScrubbingMenusPanelsAndVisibleChrome() {
        val halfMore = mutableStateOf(false)
        val ui = VideoPlayerUiStateHolder(
            initialSpeed = 1f,
            initialAutoPlayNext = true,
            initialLoopMode = 0,
            initialFullscreen = true,
            halfMoreOpen = halfMore,
        )
        ui.controlsVisible.value = false
        assertFalse(playerControlsOpen(ui))

        ui.fsScrubbing.value = true
        assertTrue(playerControlsOpen(ui))
        ui.fsScrubbing.value = false

        ui.fsPanel.value = FullscreenPanel.Danmaku
        assertTrue(playerControlsOpen(ui))
        ui.fsPanel.value = FullscreenPanel.None

        ui.qualityMenu.value = true
        assertTrue(playerControlsOpen(ui))
        ui.qualityMenu.value = false
        assertFalse(playerControlsOpen(ui))
    }

    @Test
    fun highRefreshDanmakuAndTunneledPlaybackProjectionsStayConsistent() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences()
            val controller = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            val bindings = SettingsBindings(scope, controller)
            try {
                // 默认启用 60Hz 节能弹幕与硬解隧道播放；可手动切到 120Hz 高刷弹幕
                assertFalse(bindings.danmakuHighRefresh)
                assertTrue(bindings.danmakuLowRefresh)
                assertTrue(bindings.tunneledPlayback)

                bindings.danmakuHighRefresh = true
                assertFalse(bindings.danmakuLowRefresh)
                assertFalse(controller.danmakuLowRefresh)

                bindings.tunneledPlayback = false
                assertFalse(controller.tunneledPlayback)
            } finally {
                bindings.close()
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun legacySoftwareDecoderModeNormalizesToHardwareDecoder() {
        assertEquals(0, normalizeHardwareDecoderMode(0))
        assertEquals(1, normalizeHardwareDecoderMode(1))
        assertEquals(1, normalizeHardwareDecoderMode(2))
        assertEquals(3, normalizeHardwareDecoderMode(3))
        assertEquals(3, normalizeHardwareDecoderMode(99))
    }

    @Test
    fun effectiveVideoOutputModeCombinesTargetAndDecoderDynamicRange() {
        assertEquals(
            PlaybackVideoOutputMode.Hdr,
            resolveEffectiveVideoOutputMode(PlaybackVideoOutputMode.Standard, PlaybackDynamicRange.Hdr10),
        )
        assertEquals(
            PlaybackVideoOutputMode.Hdr,
            resolveEffectiveVideoOutputMode(PlaybackVideoOutputMode.Standard, PlaybackDynamicRange.Hlg),
        )
        assertEquals(
            PlaybackVideoOutputMode.DolbyVision,
            resolveEffectiveVideoOutputMode(PlaybackVideoOutputMode.Standard, PlaybackDynamicRange.DolbyVision),
        )
        assertEquals(
            PlaybackVideoOutputMode.Hdr,
            resolveEffectiveVideoOutputMode(PlaybackVideoOutputMode.Hdr, PlaybackDynamicRange.Sdr),
        )
        assertEquals(
            PlaybackVideoOutputMode.DolbyVision,
            resolveEffectiveVideoOutputMode(PlaybackVideoOutputMode.DolbyVision, PlaybackDynamicRange.Hdr10),
        )
        assertEquals(
            PlaybackVideoOutputMode.Standard,
            resolveEffectiveVideoOutputMode(null, PlaybackDynamicRange.Sdr),
        )
    }
}
