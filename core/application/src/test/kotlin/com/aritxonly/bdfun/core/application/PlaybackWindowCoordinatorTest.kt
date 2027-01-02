package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.testing.FakeClock
import org.junit.Assert.*
import org.junit.Test

class PlaybackWindowCoordinatorTest {
    private fun phoneEnv(
        landscape: Boolean = false,
        multiWindow: Boolean = false,
        pip: Boolean = false,
        fold: Boolean = false,
        dark: Boolean = true,
    ) = WindowEnvironment(
        smallestWidthDp = 393,
        screenWidthDp = if (landscape) 851 else 393,
        screenHeightDp = if (landscape) 393 else 851,
        isLandscapeConfig = landscape,
        hasFoldPosture = fold,
        inMultiWindow = multiWindow,
        inPip = pip,
        darkPageTheme = dark,
    )

    private fun tabletEnv(landscape: Boolean = true, dark: Boolean = false) = WindowEnvironment(
        smallestWidthDp = 720,
        screenWidthDp = if (landscape) 1100 else 720,
        screenHeightDp = if (landscape) 720 else 1100,
        isLandscapeConfig = landscape,
        darkPageTheme = dark,
    )

    @Test fun sensorDebounceDeadzoneAndUnknownAngles() {
        val clock = FakeClock(1_000L)
        val window = FakePlaybackWindowPort()
        val sensor = FakeOrientationSensorPort()
        val coordinator = PlaybackWindowCoordinator(WindowScene.Video(), phoneEnv(), window, sensor, clock)
        coordinator.onCreate()
        coordinator.onResume()
        window.clearHistory()

        sensor.emitAngle(-1)
        sensor.emitAngle(45)
        sensor.emitAngle(90)
        assertTrue(window.orientations.isEmpty())

        clock.advanceBy(219L)
        sensor.emitAngle(90)
        assertTrue(window.orientations.isEmpty())

        clock.advanceBy(1L)
        sensor.emitAngle(90)
        assertEquals(listOf(ScreenOrientation.SensorLandscape), window.orientations)
    }

    @Test fun pendingRotationProtectsInFlightUntilArrivalTimeoutOrCancel() {
        val clock = FakeClock(2_000L)
        val window = FakePlaybackWindowPort()
        val sensor = FakeOrientationSensorPort()
        val coordinator = PlaybackWindowCoordinator(WindowScene.Video(), phoneEnv(), window, sensor, clock)
        coordinator.onCreate()
        coordinator.onResume()
        sensor.emitAngle(90)
        clock.advanceBy(220L)
        sensor.emitAngle(90)
        assertEquals(ScreenOrientation.SensorLandscape, window.orientations.last())
        window.clearHistory()

        // 旋转在途期间：焦点变化 / scene 刷新 / 200ms 同方向重发不得把朝向打回竖屏
        clock.advanceBy(200L)
        coordinator.onWindowFocusChanged(true)
        coordinator.updateScene(WindowScene.Video(splitPanes = false))
        assertTrue(window.orientations.isEmpty())
        assertEquals(1, window.bars.size)

        // 1500ms 超时未完成则放弃 pendingRotation，回到空闲竖屏
        clock.advanceBy(1_300L)
        coordinator.onEnvironmentChanged(phoneEnv(landscape = false))
        assertEquals(listOf(ScreenOrientation.Portrait), window.orientations)

        // 重新发起旋转并真实到达横屏配置 -> 进入全屏
        window.clearHistory()
        sensor.emitAngle(0)
        clock.advanceBy(220L)
        sensor.emitAngle(0)
        sensor.emitAngle(90)
        clock.advanceBy(220L)
        sensor.emitAngle(90)
        coordinator.onEnvironmentChanged(phoneEnv(landscape = true))
        assertTrue(coordinator.state.value.fullscreen)

        // onPause / PiP / MultiWindow / setFullscreen 也会取消在途请求
        coordinator.setFullscreen(false)
        window.clearHistory()
        coordinator.onPause()
        coordinator.onResume()
        sensor.emitAngle(0); clock.advanceBy(220L); sensor.emitAngle(0)
        sensor.emitAngle(90); clock.advanceBy(220L); sensor.emitAngle(90)
        assertEquals(ScreenOrientation.SensorLandscape, window.orientations.last())
        coordinator.onPause()
        coordinator.onResume()
        assertEquals(ScreenOrientation.Portrait, window.orientations.last())
    }

    @Test fun portraitVideoPoseEntersPortraitFullscreenDirectlyOrFollowsSetting() {
        val clock = FakeClock(5_000L)
        val window = FakePlaybackWindowPort()
        val sensor = FakeOrientationSensorPort()
        val coordinator = PlaybackWindowCoordinator(
            WindowScene.Video(portraitVideo = true, portraitVideoFullscreenPortrait = true),
            phoneEnv(), window, sensor, clock,
        )
        coordinator.onCreate()
        coordinator.onResume()
        window.clearHistory()

        sensor.emitAngle(90)
        clock.advanceBy(220L)
        sensor.emitAngle(90)
        assertTrue(coordinator.state.value.fullscreen)
        assertTrue(coordinator.state.value.portraitFullscreen)
        assertTrue(coordinator.state.value.orientationLocked)
        assertEquals(ScreenOrientation.Portrait, coordinator.state.value.appliedOrientation)
        assertTrue(window.orientations.none { it == ScreenOrientation.SensorLandscape })

        // 关闭“竖屏视频竖屏全屏”开关后改为请求横屏
        coordinator.setFullscreen(false)
        coordinator.updateScene(WindowScene.Video(portraitVideo = true, portraitVideoFullscreenPortrait = false))
        window.clearHistory()
        sensor.emitAngle(0); clock.advanceBy(220L); sensor.emitAngle(0)
        sensor.emitAngle(90); clock.advanceBy(220L); sensor.emitAngle(90)
        assertEquals(listOf(ScreenOrientation.SensorLandscape), window.orientations)
    }

    @Test fun storyModeLatchesOnceWithoutSnapbackAfterExit() {
        val window = FakePlaybackWindowPort()
        val sensor = FakeOrientationSensorPort()
        val coordinator = PlaybackWindowCoordinator(WindowScene.Video(storyMode = true), phoneEnv(), window, sensor)
        coordinator.onCreate()
        coordinator.onResume()
        assertTrue(coordinator.state.value.fullscreen)
        assertFalse(sensor.angleSensorActive)
        assertFalse(coordinator.handleBack())
        assertEquals(true, coordinator.state.value.systemBars?.statusBarVisible)

        coordinator.setFullscreen(false)
        assertFalse(coordinator.state.value.fullscreen)
        coordinator.updateScene(WindowScene.Video(storyMode = true))
        assertFalse(coordinator.state.value.fullscreen)

        // 普通点播 -> storyMode false->true 触发一次 latch
        val normal = PlaybackWindowCoordinator(WindowScene.Video(storyMode = false), phoneEnv(), FakePlaybackWindowPort())
        normal.onCreate()
        assertFalse(normal.state.value.fullscreen)
        normal.updateScene(WindowScene.Video(storyMode = true))
        assertTrue(normal.state.value.fullscreen)

        // 横屏视频直接原子进入竖屏信息流，必须保持竖屏且不得先闪一帧横屏
        val landscapeWindow = FakePlaybackWindowPort()
        val landscapeVideo = PlaybackWindowCoordinator(
            WindowScene.Video(portraitVideo = false, storyMode = false),
            phoneEnv(),
            landscapeWindow,
        )
        landscapeVideo.onCreate()
        landscapeVideo.onResume()
        landscapeWindow.clearHistory()
        landscapeVideo.enterStoryMode()
        assertTrue(landscapeVideo.state.value.fullscreen)
        assertTrue(landscapeVideo.state.value.portraitFullscreen)
        assertTrue(landscapeWindow.orientations.isEmpty())
        assertEquals(ScreenOrientation.Portrait, landscapeVideo.state.value.appliedOrientation)
    }

    @Test fun fullscreenLockBlocksSensorClearsOnExitAndKeepsQuadrant() {
        val clock = FakeClock(1_000L)
        val window = FakePlaybackWindowPort()
        val sensor = FakeOrientationSensorPort()
        val coordinator = PlaybackWindowCoordinator(WindowScene.Video(), phoneEnv(), window, sensor, clock)
        coordinator.onCreate()
        coordinator.onResume()
        sensor.emitAngle(90)
        clock.advanceBy(220L)
        sensor.emitAngle(90)
        coordinator.onEnvironmentChanged(phoneEnv(landscape = true))

        coordinator.setFullscreenLocked(true)
        assertTrue(coordinator.state.value.fullscreenLocked)
        assertEquals(ScreenOrientation.Locked, coordinator.state.value.appliedOrientation)
        window.clearHistory()

        sensor.emitAngle(0)
        clock.advanceBy(220L)
        sensor.emitAngle(0)
        assertTrue(window.orientations.isEmpty())

        // 退出全屏时自动清零锁，但保留当前横置象限，不会因横拿手机立刻弹回全屏
        coordinator.setFullscreen(false)
        assertFalse(coordinator.state.value.fullscreen)
        assertFalse(coordinator.state.value.fullscreenLocked)
        window.clearHistory()
        sensor.emitAngle(90)
        clock.advanceBy(220L)
        sensor.emitAngle(90)
        assertTrue(window.orientations.isEmpty())
        assertFalse(coordinator.state.value.fullscreen)
    }

    @Test fun tabletFoldMultiWindowAndIdleOrientation() {
        val phoneWindow = FakePlaybackWindowPort()
        val phone = PlaybackWindowCoordinator(WindowScene.Video(), phoneEnv(), phoneWindow)
        phone.onCreate()
        assertEquals(listOf(ScreenOrientation.Portrait), phoneWindow.orientations)

        val tabletWindow = FakePlaybackWindowPort()
        val tablet = PlaybackWindowCoordinator(WindowScene.Video(), tabletEnv(landscape = false), tabletWindow)
        tablet.onCreate()
        assertEquals(listOf(ScreenOrientation.Unspecified), tabletWindow.orientations)

        val foldWindow = FakePlaybackWindowPort()
        val fold = PlaybackWindowCoordinator(WindowScene.Video(), phoneEnv(fold = true), foldWindow)
        fold.onCreate()
        assertEquals(listOf(ScreenOrientation.Unspecified), foldWindow.orientations)

        val multiWindow = FakePlaybackWindowPort()
        val multi = PlaybackWindowCoordinator(WindowScene.Video(), phoneEnv(multiWindow = true), multiWindow)
        multi.onCreate()
        assertTrue(multiWindow.orientations.isEmpty())
    }

    @Test fun pipFocusDeathDestroyAndRotationLockObserver() {
        val window = FakePlaybackWindowPort()
        val sensor = FakeOrientationSensorPort(systemRotationLocked = true)
        val coordinator = PlaybackWindowCoordinator(WindowScene.Video(), phoneEnv(), window, sensor)
        coordinator.onCreate()
        coordinator.onResume()
        assertTrue(sensor.lockObserverActive)
        assertFalse(sensor.angleSensorActive)

        sensor.emitLockChanged(false)
        assertTrue(sensor.angleSensorActive)

        // 进 PiP 抑制写入并停止传感器，出 PiP 强制重同步朝向与系统栏
        coordinator.onEnvironmentChanged(phoneEnv(pip = true))
        assertFalse(sensor.lockObserverActive)
        assertFalse(sensor.angleSensorActive)
        window.clearHistory()
        coordinator.onEnvironmentChanged(phoneEnv(pip = true))
        coordinator.setFullscreen(true)
        assertTrue(window.orientations.isEmpty())
        assertTrue(window.bars.isEmpty())

        coordinator.onEnvironmentChanged(phoneEnv(pip = false))
        assertEquals(1, window.orientations.size)
        assertEquals(1, window.bars.size)

        // Focus resyncs bars only
        window.clearHistory()
        coordinator.onWindowFocusChanged(true)
        assertTrue(window.orientations.isEmpty())
        assertEquals(1, window.bars.size)

        // !isAlive & onDestroy suppress writes
        window.clearHistory()
        window.isAlive = false
        coordinator.setFullscreen(false)
        assertTrue(window.orientations.isEmpty())
        assertTrue(window.bars.isEmpty())

        window.isAlive = true
        coordinator.onDestroy()
        assertFalse(sensor.angleSensorActive)
        assertFalse(sensor.lockObserverActive)
        coordinator.setFullscreen(true)
        assertTrue(window.orientations.isEmpty())
    }

    @Test fun videoSystemBarsFourStates() {
        val window = FakePlaybackWindowPort()
        val coordinator = PlaybackWindowCoordinator(
            WindowScene.Video(splitPanes = true, immersiveStatusBar = false),
            tabletEnv(landscape = true, dark = false),
            window,
        )
        coordinator.onCreate()
        assertEquals(
            SystemBarsSpec(true, true, lightStatusBars = true, lightNavigationBars = true, transientBySwipe = false),
            window.bars.last(),
        )

        coordinator.updateScene(WindowScene.Video(splitPanes = false, immersiveStatusBar = true))
        assertEquals(
            SystemBarsSpec(false, true, lightStatusBars = false, lightNavigationBars = true, transientBySwipe = true),
            window.bars.last(),
        )

        coordinator.setFullscreen(true)
        assertEquals(
            SystemBarsSpec(false, false, lightStatusBars = false, lightNavigationBars = false, transientBySwipe = true),
            window.bars.last(),
        )

        coordinator.updateScene(WindowScene.Video(storyMode = true))
        assertEquals(
            SystemBarsSpec(true, true, lightStatusBars = false, lightNavigationBars = false, transientBySwipe = true),
            window.bars.last(),
        )
    }

    @Test fun livePortraitWideSplitAndCompactBackFlow() {
        val compactWindow = FakePlaybackWindowPort()
        val live = PlaybackWindowCoordinator(WindowScene.Live(portraitStream = true), phoneEnv(), compactWindow)
        live.onCreate()
        assertEquals(ScreenOrientation.Portrait, compactWindow.orientations.last())
        assertTrue(live.state.value.orientationLocked)
        live.setFullscreen(true)
        assertFalse(live.state.value.fullscreen)

        // 切为横屏直播后支持切换与 Back 退出
        live.updateScene(WindowScene.Live(portraitStream = false, autoRotate = true))
        live.toggleOrientation()
        assertEquals(ScreenOrientation.SensorLandscape, compactWindow.orientations.last())
        live.onEnvironmentChanged(phoneEnv(landscape = true))
        assertTrue(live.state.value.fullscreen)
        assertEquals(false, live.state.value.systemBars?.statusBarVisible)
        assertTrue(live.handleBack())
        assertEquals(ScreenOrientation.Portrait, compactWindow.orientations.last())

        // 平板横屏进入 wideSplit
        val tabletWindow = FakePlaybackWindowPort()
        val tabletLive = PlaybackWindowCoordinator(WindowScene.Live(), tabletEnv(landscape = true), tabletWindow)
        tabletLive.onCreate()
        assertTrue(tabletLive.state.value.wideSplit)
        assertFalse(tabletLive.state.value.fullscreen)
        tabletLive.toggleOrientation()
        assertTrue(tabletLive.state.value.wideFullscreen)
        assertTrue(tabletLive.state.value.fullscreen)
        assertEquals(false, tabletWindow.bars.last().statusBarVisible)
        assertTrue(tabletLive.handleBack())
        assertFalse(tabletLive.state.value.wideFullscreen)
    }

    @Test fun localAutoOrientationIsOneShotPerMediaAndManualToggleWorks() {
        val tabletWindow = FakePlaybackWindowPort()
        val tabletLocal = PlaybackWindowCoordinator(WindowScene.Local(), tabletEnv(landscape = true), tabletWindow)
        tabletLocal.onCreate()
        tabletLocal.updateScene(WindowScene.Local(mediaKey = "m1", videoWidth = 1920, videoHeight = 1080))
        assertTrue(tabletWindow.orientations.isEmpty())

        val phoneWindow = FakePlaybackWindowPort()
        val phoneLocal = PlaybackWindowCoordinator(WindowScene.Local(), phoneEnv(landscape = false), phoneWindow)
        phoneLocal.onCreate()
        phoneLocal.updateScene(WindowScene.Local(mediaKey = "v1", videoWidth = 0, videoHeight = 0))
        assertTrue(phoneWindow.orientations.isEmpty())

        phoneLocal.updateScene(WindowScene.Local(mediaKey = "v1", videoWidth = 1920, videoHeight = 1080))
        assertEquals(listOf(ScreenOrientation.SensorLandscape), phoneWindow.orientations)

        // 同 mediaKey 不重复写；手动切换后再发同 mediaKey 也不覆盖手动方向
        phoneLocal.onEnvironmentChanged(phoneEnv(landscape = true))
        phoneLocal.toggleOrientation()
        assertEquals(ScreenOrientation.Portrait, phoneWindow.orientations.last())
        phoneLocal.updateScene(WindowScene.Local(mediaKey = "v1", videoWidth = 1920, videoHeight = 1080))
        assertEquals(ScreenOrientation.Portrait, phoneWindow.orientations.last())

        // 新竖屏视频触发一次 Portrait
        phoneLocal.updateScene(WindowScene.Local(mediaKey = "v2", videoWidth = 1080, videoHeight = 1920))
        assertEquals(ScreenOrientation.Portrait, phoneWindow.orientations.last())
        assertEquals(
            SystemBarsSpec(false, false, lightStatusBars = false, lightNavigationBars = false, transientBySwipe = true),
            phoneWindow.bars.last(),
        )
    }
}
