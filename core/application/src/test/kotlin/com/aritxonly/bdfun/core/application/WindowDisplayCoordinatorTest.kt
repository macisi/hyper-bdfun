package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.DOLBY_VISION_DANMAKU_ALPHA_SCALE
import com.aritxonly.bdfun.core.domain.HDR_DANMAKU_ALPHA_SCALE
import com.aritxonly.bdfun.core.domain.HDR_HEADROOM_SYSTEM_DEFAULT
import com.aritxonly.bdfun.core.testing.FakeClock
import org.junit.Assert.*
import org.junit.Test

class WindowDisplayCoordinatorTest {
    private fun phoneEnv(panelHz: Float = 120f, inPip: Boolean = false) = DisplayEnvironment(
        smallestWidthDp = 393,
        panelMaxRefreshHz = panelHz,
        inPip = inPip,
    )

    private fun tabletEnv(panelHz: Float = 144f) = DisplayEnvironment(
        smallestWidthDp = 720,
        panelMaxRefreshHz = panelHz,
    )

    @Test fun playbackStrictlyPreemptsScaffoldInlineAndFullscreenWithoutClobber() {
        val clock = FakeClock(1_000L)
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        val scaffold = coordinator.acquireScaffoldLease(ScaffoldDisplaySpec(enabled = true))
        scheduler.advanceAndRun(1_500L)
        assertEquals(WindowVrrSpec(1f, false), window.vrrHistory.last())

        val surface = FakeSurfaceFrameRatePort()
        // 半屏内嵌播放器先于全屏抢占 Scaffold：刚进入 1500ms 交互期内交还 0f 让评论 120Hz 丝滑滚动，静止后按视频+60Hz 弹幕落档
        val player = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(enabled = true, fullscreen = false, playing = true, videoFps = 24f, danmakuActive = true),
            surface = surface,
        )
        assertEquals(ActiveVrrOwner.Playback, coordinator.state.value.vrrOwner)
        assertEquals(WindowVrrSpec(0f, false), window.vrrHistory.last())
        scheduler.advanceAndRun(1_500L)
        assertEquals(WindowVrrSpec(60f, true), window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec(24f, true), surface.history.last())

        // 切入全屏后 Scaffold 的后台更新与触摸不得覆盖播放器 24Hz 与 Surface FIXED_SOURCE
        player.update(PlaybackDisplaySpec(enabled = true, fullscreen = true, playing = true, videoFps = 23.976f))
        assertEquals(WindowVrrSpec(24f, true), window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec(24f, true), surface.history.last())

        window.clearHistory()
        scaffold.update(ScaffoldDisplaySpec(enabled = true, backgroundPlaying = true, backgroundFullscreen = true))
        scaffold.recordTouch()
        assertTrue(window.vrrHistory.isEmpty())
        assertEquals(WindowVrrSpec(24f, true), coordinator.state.value.vrr)

        // 播放器关闭后先清 Surface，再交还 Scaffold 仲裁
        player.close()
        assertEquals(SurfaceFrameRateSpec.Clear, surface.history.last())
        assertEquals(ActiveVrrOwner.Scaffold, coordinator.state.value.vrrOwner)
    }

    @Test fun twoPaneScaffoldSharesTouchClockAndCancelsSchedulerWhenSettled() {
        val clock = FakeClock(2_000L)
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        val leftPane = coordinator.acquireScaffoldLease(ScaffoldDisplaySpec(enabled = true))
        val rightPane = coordinator.acquireScaffoldLease(ScaffoldDisplaySpec(enabled = true))
        assertEquals(0f, coordinator.state.value.vrr.windowHz, 0f)
        assertEquals(3_500L, coordinator.state.value.nextDeadlineMs)

        scheduler.advanceAndRun(1_000L)
        rightPane.recordTouch()
        assertEquals(4_500L, coordinator.state.value.nextDeadlineMs)

        scheduler.advanceAndRun(1_499L)
        assertEquals(0f, coordinator.state.value.vrr.windowHz, 0f)
        scheduler.advanceAndRun(1L)
        assertEquals(1f, coordinator.state.value.vrr.windowHz, 0f)
        assertNull(coordinator.state.value.nextDeadlineMs)
        assertFalse(scheduler.hasPending)

        // 任一栏关闭 smartRefresh 时，合并结果跟随显式关闭并撤销调度
        leftPane.update(ScaffoldDisplaySpec(enabled = false))
        assertEquals(0f, coordinator.state.value.vrr.windowHz, 0f)
        assertFalse(scheduler.hasPending)
    }

    @Test fun playbackInteractionLingerLasts1200msThenLocksSurface() {
        val clock = FakeClock(10_000L)
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val surface = FakeSurfaceFrameRatePort()
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        val player = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(enabled = true, fullscreen = true, playing = true, videoFps = 23.976f),
            surface = surface,
        )
        assertEquals(WindowVrrSpec(24f, true), window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec(24f, true), surface.history.last())

        player.bumpInteraction()
        assertEquals(WindowVrrSpec(120f, true), window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec.Clear, surface.history.last())
        assertEquals(11_200L, coordinator.state.value.nextDeadlineMs)

        scheduler.advanceAndRun(1_199L)
        assertEquals(WindowVrrSpec(120f, true), coordinator.state.value.vrr)
        assertEquals(SurfaceFrameRateSpec.Clear, coordinator.state.value.surface)

        scheduler.advanceAndRun(1L)
        assertEquals(WindowVrrSpec(24f, true), window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec(24f, true), surface.history.last())
        assertNull(coordinator.state.value.nextDeadlineMs)
        assertFalse(scheduler.hasPending)
    }

    @Test fun highRefreshDanmakuKeepsPanelMaxRefreshAndUnlocksSurface() {
        val clock = FakeClock()
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val surface = FakeSurfaceFrameRatePort()
        val coordinator = WindowDisplayCoordinator(phoneEnv(120f), window, scheduler, clock)

        val player = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(
                enabled = true,
                fullscreen = true,
                playing = true,
                videoFps = 24f,
                highRefreshDanmaku = true,
            ),
            surface = surface,
        )
        assertEquals(WindowVrrSpec(120f, true), window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec.Clear, coordinator.state.value.surface)
        assertTrue(surface.history.isEmpty())

        // 关闭高刷弹幕后锁 24Hz；再次开启时立刻清除 Surface 锁频并恢复 120Hz
        player.update(PlaybackDisplaySpec(enabled = true, fullscreen = true, playing = true, videoFps = 24f, highRefreshDanmaku = false))
        assertEquals(SurfaceFrameRateSpec(24f, true), surface.history.last())
        player.update(PlaybackDisplaySpec(enabled = true, fullscreen = true, playing = true, videoFps = 24f, highRefreshDanmaku = true))
        assertEquals(WindowVrrSpec(120f, true), window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec.Clear, surface.history.last())
    }

    @Test fun overlappingPlaybackLeasesUseLifoAndClearOutgoingSurface() {
        val clock = FakeClock()
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val firstSurface = FakeSurfaceFrameRatePort()
        val secondSurface = FakeSurfaceFrameRatePort()
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        val first = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(fullscreen = true, playing = true, videoFps = 24f),
            surface = firstSurface,
        )
        assertEquals(SurfaceFrameRateSpec(24f, true), firstSurface.history.last())

        val second = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(fullscreen = true, playing = true, videoFps = 60f),
            surface = secondSurface,
        )
        assertEquals(SurfaceFrameRateSpec.Clear, firstSurface.history.last())
        assertEquals(SurfaceFrameRateSpec(60f, true), secondSurface.history.last())
        assertEquals(WindowVrrSpec(60f, true), window.vrrHistory.last())

        second.close()
        assertEquals(SurfaceFrameRateSpec.Clear, secondSurface.history.last())
        assertEquals(SurfaceFrameRateSpec(24f, true), firstSurface.history.last())
        assertEquals(WindowVrrSpec(24f, true), window.vrrHistory.last())
        first.close()
    }

    @Test fun overlappingHdrLeasesHoldUntilLastReleasesAndDeriveDanmakuAlpha() {
        val clock = FakeClock()
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        val hdrLease = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(fullscreen = true, outputMode = PlaybackVideoOutputMode.Hdr),
        )
        assertEquals(listOf(WindowHdrSpec(true, HDR_HEADROOM_SYSTEM_DEFAULT)), window.hdrHistory)
        assertEquals(HDR_DANMAKU_ALPHA_SCALE, coordinator.state.value.danmakuAlphaScale, 0.001f)

        val dvLease = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(fullscreen = true, outputMode = PlaybackVideoOutputMode.DolbyVision),
        )
        // 已是 HDR 开启且 headroom 同为 0f，不重复写入硬件，弹幕系数随获胜租约切到杜比档
        assertEquals(1, window.hdrHistory.size)
        assertEquals(DOLBY_VISION_DANMAKU_ALPHA_SCALE, coordinator.state.value.danmakuAlphaScale, 0.001f)

        hdrLease.close()
        assertEquals(1, window.hdrHistory.size)
        assertEquals(DOLBY_VISION_DANMAKU_ALPHA_SCALE, coordinator.state.value.danmakuAlphaScale, 0.001f)

        dvLease.close()
        assertEquals(WindowHdrSpec.Off, window.hdrHistory.last())
        assertEquals(1f, coordinator.state.value.danmakuAlphaScale, 0.001f)
    }

    @Test fun pipClearsVrrAndSurfaceWhilePreservingHdr() {
        val clock = FakeClock()
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val surface = FakeSurfaceFrameRatePort()
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(
                fullscreen = true,
                playing = true,
                videoFps = 24f,
                outputMode = PlaybackVideoOutputMode.Hdr,
            ),
            surface = surface,
        )
        window.clearHistory()
        surface.clearHistory()

        coordinator.onEnvironmentChanged(phoneEnv(inPip = true))
        assertEquals(ActiveVrrOwner.None, coordinator.state.value.vrrOwner)
        assertEquals(WindowVrrSpec.Default, window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec.Clear, surface.history.last())
        assertTrue(coordinator.state.value.hdr.hdrEnabled)
        assertTrue(window.hdrHistory.isEmpty())

        coordinator.onEnvironmentChanged(phoneEnv(inPip = false))
        assertEquals(WindowVrrSpec(24f, true), window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec(24f, true), surface.history.last())
    }

    @Test fun audioOnlyExitsVrrSurfaceAndHdrAndTabletExemptsVrr() {
        val clock = FakeClock()
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val surface = FakeSurfaceFrameRatePort()
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        val player = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(
                fullscreen = true,
                playing = true,
                videoFps = 24f,
                outputMode = PlaybackVideoOutputMode.DolbyVision,
            ),
            surface = surface,
        )
        assertTrue(coordinator.state.value.hdr.hdrEnabled)

        player.update(
            PlaybackDisplaySpec(
                fullscreen = true,
                playing = true,
                audioOnly = true,
                videoFps = 24f,
                outputMode = PlaybackVideoOutputMode.DolbyVision,
            ),
        )
        assertEquals(WindowVrrSpec.Default, window.vrrHistory.last())
        assertEquals(SurfaceFrameRateSpec.Clear, surface.history.last())
        assertFalse(coordinator.state.value.hdr.hdrEnabled)
        assertEquals(WindowHdrSpec.Off, window.hdrHistory.last())
        assertEquals(1f, coordinator.state.value.danmakuAlphaScale, 0.001f)

        // 平板豁免 VRR 写入（交还 0f），但仍保留 HDR
        val tabletWindow = FakeWindowDisplayPort(panelMaxHz = 144f)
        val tabletCoordinator = WindowDisplayCoordinator(tabletEnv(), tabletWindow, FakeDisplayScheduler(clock), clock)
        tabletCoordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(fullscreen = true, playing = true, videoFps = 24f, outputMode = PlaybackVideoOutputMode.Hdr),
        )
        assertEquals(WindowVrrSpec.Default, tabletCoordinator.state.value.vrr)
        assertTrue(tabletCoordinator.state.value.hdr.hdrEnabled)
    }

    @Test fun focusRegainDeadWindowAndDestroyAreSafe() {
        val clock = FakeClock()
        val window = FakeWindowDisplayPort(panelMaxHz = 120f)
        val scheduler = FakeDisplayScheduler(clock)
        val surface = FakeSurfaceFrameRatePort()
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        val player = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(
                fullscreen = true,
                playing = true,
                videoFps = 24f,
                outputMode = PlaybackVideoOutputMode.Hdr,
            ),
            surface = surface,
        )
        window.clearHistory()
        window.panelMaxHz = 90f
        coordinator.onWindowFocusChanged(true)
        assertEquals(1, window.vrrHistory.size)
        assertEquals(1, window.vrrCacheResetCount)
        assertEquals(2, window.touchBoostCount)

        // 窗口失活时不写硬件
        window.clearHistory()
        window.isAlive = false
        player.bumpInteraction()
        assertTrue(window.vrrHistory.isEmpty())

        // 销毁后在窗口存活条件下清空 Surface、还原 VRR 与 HDR，且后续调用安全无副作用
        window.isAlive = true
        surface.clearHistory()
        coordinator.onDestroy()
        assertEquals(SurfaceFrameRateSpec.Clear, surface.history.last())
        assertEquals(WindowVrrSpec.Default, window.vrrHistory.last())
        assertEquals(WindowHdrSpec.Off, window.hdrHistory.last())
        assertFalse(scheduler.hasPending)

        window.clearHistory()
        player.update(PlaybackDisplaySpec(fullscreen = true, playing = true))
        player.close()
        coordinator.onWindowFocusChanged(true)
        assertTrue(window.vrrHistory.isEmpty())
    }

    @Test fun inlineWindowTouchImmediatelyReleasesTo120HzThenRelocksAfter1500msIdle() {
        val clock = FakeClock(5_000L)
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val surface = FakeSurfaceFrameRatePort()
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(
                enabled = true,
                fullscreen = false,
                playing = true,
                videoFps = 30f,
                danmakuActive = true,
            ),
            surface = surface,
        )
        assertEquals(WindowVrrSpec(0f, false), coordinator.state.value.vrr)
        scheduler.advanceAndRun(1_500L)
        assertEquals(WindowVrrSpec(60f, true), coordinator.state.value.vrr)
        assertEquals(SurfaceFrameRateSpec(30f, true), coordinator.state.value.surface)

        // 触摸评论区瞬间释放窗口与 Surface 锁频
        coordinator.recordWindowTouch()
        assertEquals(WindowVrrSpec(0f, false), coordinator.state.value.vrr)
        assertEquals(SurfaceFrameRateSpec.Clear, coordinator.state.value.surface)

        // 200ms 内连续滑动节流不重复触发无效硬件写入，1500ms 后重新落回 60Hz + 30Hz Surface
        window.clearHistory()
        scheduler.advanceAndRun(100L)
        coordinator.recordWindowTouch()
        assertTrue(window.vrrHistory.isEmpty())

        scheduler.advanceAndRun(1_500L)
        assertEquals(WindowVrrSpec(60f, true), coordinator.state.value.vrr)
        assertEquals(SurfaceFrameRateSpec(30f, true), coordinator.state.value.surface)
    }

    @Test fun scaffoldWindowTouchWakesImmediatelyFromIdleAndThrottlesRapidMovesWithin200ms() {
        val clock = FakeClock(2_000L)
        val window = FakeWindowDisplayPort()
        val scheduler = FakeDisplayScheduler(clock)
        val coordinator = WindowDisplayCoordinator(phoneEnv(), window, scheduler, clock)

        coordinator.acquireScaffoldLease(ScaffoldDisplaySpec(enabled = true))
        assertEquals(0f, coordinator.state.value.vrr.windowHz, 0f)
        assertEquals(1, scheduler.scheduleCalls)
        assertEquals(3_500L, coordinator.state.value.nextDeadlineMs)

        // 200ms 内的连续 MOVE 触摸节流，不触发重复 reconcile 与调度器重排
        scheduler.advanceAndRun(50L)
        coordinator.recordWindowTouch()
        scheduler.advanceAndRun(149L)
        coordinator.recordWindowTouch()
        assertEquals(1, scheduler.scheduleCalls)
        assertEquals(3_500L, coordinator.state.value.nextDeadlineMs)

        // 满 200ms 后触摸正常刷新 1500ms 空闲截止时间
        scheduler.advanceAndRun(1L)
        coordinator.recordWindowTouch()
        assertEquals(2, scheduler.scheduleCalls)
        assertEquals(3_700L, coordinator.state.value.nextDeadlineMs)

        // 进入 1Hz 空闲后触摸立即唤醒并重新排程
        scheduler.advanceAndRun(1_500L)
        assertEquals(WindowVrrSpec(1f, false), coordinator.state.value.vrr)
        scheduler.advanceAndRun(10L)
        coordinator.recordWindowTouch()
        assertEquals(WindowVrrSpec(0f, false), coordinator.state.value.vrr)
        assertEquals(3, scheduler.scheduleCalls)
        assertEquals(5_210L, coordinator.state.value.nextDeadlineMs)
    }
}
