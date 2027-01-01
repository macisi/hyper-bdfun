package com.aritxonly.bdfun.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import com.aritxonly.bdfun.core.application.DisplayEnvironment
import com.aritxonly.bdfun.core.application.DisplaySchedulerPort
import com.aritxonly.bdfun.core.application.PlaybackDisplaySpec
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.WindowDisplayCoordinator
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class AndroidWindowDisplayAdapterTest {
    @Test
    fun overlappingHdrLeasesCaptureBaselineOnceAndRestoreWhenLastCloses() {
        val controller = Robolectric.buildActivity(Activity::class.java).create()
        val activity = controller.get()
        val window = activity.window
        val initialColorMode = window.colorMode
        val initialFormat = window.attributes.format

        val adapter = AndroidWindowDisplayAdapter(window) { !activity.isFinishing && !activity.isDestroyed }
        val noopScheduler = object : DisplaySchedulerPort {
            override fun schedule(delayMs: Long, task: () -> Unit) = Unit
            override fun cancel() = Unit
        }
        val coordinator = WindowDisplayCoordinator(
            initialEnvironment = DisplayEnvironment(smallestWidthDp = 393),
            window = adapter,
            scheduler = noopScheduler,
        )

        val first = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(fullscreen = true, outputMode = PlaybackVideoOutputMode.Hdr),
        )
        val second = coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(fullscreen = true, outputMode = PlaybackVideoOutputMode.DolbyVision),
        )
        try {
            assertEquals(ActivityInfo.COLOR_MODE_HDR, window.colorMode)
            assertEquals(PixelFormat.RGBA_1010102, window.attributes.format)

            // 第一个 HDR 租约退出时不得还原窗口基线
            first.close()
            assertEquals(ActivityInfo.COLOR_MODE_HDR, window.colorMode)
            assertEquals(PixelFormat.RGBA_1010102, window.attributes.format)

            // 最后一个 HDR 租约退出后完整还原初始 colorMode 与 pixelFormat
            second.close()
            assertEquals(initialColorMode, window.colorMode)
            assertEquals(initialFormat, window.attributes.format)
        } finally {
            coordinator.onDestroy()
            controller.destroy()
        }
    }

    @Test
    fun focusRegainResetsAdapterVrrCacheAndReappliesPreferredRefreshRate() {
        val controller = Robolectric.buildActivity(Activity::class.java).create()
        val activity = controller.get()
        val window = activity.window
        val adapter = AndroidWindowDisplayAdapter(window) { !activity.isFinishing && !activity.isDestroyed }
        val noopScheduler = object : DisplaySchedulerPort {
            override fun schedule(delayMs: Long, task: () -> Unit) = Unit
            override fun cancel() = Unit
        }
        val coordinator = WindowDisplayCoordinator(
            initialEnvironment = DisplayEnvironment(smallestWidthDp = 393),
            window = adapter,
            scheduler = noopScheduler,
        )

        coordinator.acquirePlaybackLease(
            PlaybackDisplaySpec(fullscreen = true, playing = true, videoFps = 60f),
        )
        try {
            assertEquals(60f, window.attributes.preferredRefreshRate, 0.01f)

            // 模拟切窗/系统重置窗口 preferredRefreshRate；焦点恢复必须穿透适配器本地缓存重新下发
            window.attributes = window.attributes.apply { preferredRefreshRate = 0f }
            assertEquals(0f, window.attributes.preferredRefreshRate, 0.01f)

            coordinator.onWindowFocusChanged(true)
            assertEquals(60f, window.attributes.preferredRefreshRate, 0.01f)
        } finally {
            coordinator.onDestroy()
            controller.destroy()
        }
    }
}
