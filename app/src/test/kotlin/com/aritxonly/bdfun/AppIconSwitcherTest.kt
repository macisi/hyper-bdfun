package com.aritxonly.bdfun

import com.aritxonly.bdfun.core.application.PlaybackSessionState
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.domain.AppIconVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconSwitcherTest {
    @Test
    fun `returns no changes when component state already matches target`() {
        assertTrue(
            planAppIconComponentUpdates(
                target = AppIconVariant.HyperBlue,
                blueEnabled = true,
                pinkEnabled = false,
            ).isEmpty(),
        )
        assertTrue(
            planAppIconComponentUpdates(
                target = AppIconVariant.BiliPink,
                blueEnabled = false,
                pinkEnabled = true,
            ).isEmpty(),
        )
    }

    @Test
    fun `enables target alias before disabling old alias when switching blue to pink`() {
        val changes = planAppIconComponentUpdates(
            target = AppIconVariant.BiliPink,
            blueEnabled = true,
            pinkEnabled = false,
        )
        assertEquals(
            listOf(
                ComponentStateChange(LauncherAliasPink, enabled = true),
                ComponentStateChange(LauncherAliasBlue, enabled = false),
            ),
            changes,
        )
    }

    @Test
    fun `enables target alias before disabling old alias when switching pink to blue`() {
        val changes = planAppIconComponentUpdates(
            target = AppIconVariant.HyperBlue,
            blueEnabled = false,
            pinkEnabled = true,
        )
        assertEquals(
            listOf(
                ComponentStateChange(LauncherAliasBlue, enabled = true),
                ComponentStateChange(LauncherAliasPink, enabled = false),
            ),
            changes,
        )
    }

    @Test
    fun `recovers cleanly when both aliases are enabled or both disabled`() {
        assertEquals(
            listOf(ComponentStateChange(LauncherAliasPink, enabled = false)),
            planAppIconComponentUpdates(
                target = AppIconVariant.HyperBlue,
                blueEnabled = true,
                pinkEnabled = true,
            ),
        )
        assertEquals(
            listOf(ComponentStateChange(LauncherAliasPink, enabled = true)),
            planAppIconComponentUpdates(
                target = AppIconVariant.BiliPink,
                blueEnabled = false,
                pinkEnabled = false,
            ),
        )
    }

    @Test
    fun `playback blocking predicate allows paused and ended sessions`() {
        assertFalse(isPlaybackBlockingIconSync(PlaybackSessionState(active = false, playback = PlaybackSnapshot(playing = true))))
        assertTrue(isPlaybackBlockingIconSync(PlaybackSessionState(active = true, playback = PlaybackSnapshot(playing = true))))
        assertTrue(
            isPlaybackBlockingIconSync(
                PlaybackSessionState(
                    active = true,
                    playback = PlaybackSnapshot(playing = false, playWhenReady = true, ended = false),
                ),
            ),
        )
        assertFalse(
            isPlaybackBlockingIconSync(
                PlaybackSessionState(
                    active = true,
                    playback = PlaybackSnapshot(playing = false, playWhenReady = false, ended = false),
                ),
            ),
        )
        assertFalse(
            isPlaybackBlockingIconSync(
                PlaybackSessionState(
                    active = true,
                    playback = PlaybackSnapshot(playing = false, playWhenReady = true, ended = true),
                ),
            ),
        )
    }

    @Test
    fun `coordinator syncs immediately only when last activity stops and playback is idle`() {
        var syncCount = 0
        val coordinator = AppIconSyncCoordinator { syncCount += 1 }
        coordinator.onActivityStarted()
        coordinator.onActivityStarted()
        coordinator.onActivityStopped(isChangingConfigurations = false, playbackBusy = false)
        assertEquals(0, syncCount)
        coordinator.onActivityStopped(isChangingConfigurations = true, playbackBusy = false)
        assertEquals(0, syncCount)
        coordinator.onActivityStarted()
        coordinator.onActivityStopped(isChangingConfigurations = false, playbackBusy = false)
        assertEquals(1, syncCount)
    }

    @Test
    fun `coordinator defers sync during playback and retries once when playback stops in background`() {
        var syncCount = 0
        val coordinator = AppIconSyncCoordinator { syncCount += 1 }
        coordinator.onActivityStarted()
        coordinator.onActivityStopped(isChangingConfigurations = false, playbackBusy = true)
        assertEquals(0, syncCount)
        coordinator.onPlaybackBusyChanged(playbackBusy = false)
        assertEquals(1, syncCount)
        coordinator.onPlaybackBusyChanged(playbackBusy = false)
        assertEquals(1, syncCount)
    }

    @Test
    fun `coordinator cancels deferred sync when user returns to foreground`() {
        var syncCount = 0
        val coordinator = AppIconSyncCoordinator { syncCount += 1 }
        coordinator.onActivityStarted()
        coordinator.onActivityStopped(isChangingConfigurations = false, playbackBusy = true)
        coordinator.onActivityStarted()
        coordinator.onPlaybackBusyChanged(playbackBusy = false)
        assertEquals(0, syncCount)
    }
}
