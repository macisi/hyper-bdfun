package com.aritxonly.bdfun.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import com.aritxonly.bdfun.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class PlayerWindowHdrControllerTest {
    @Test
    fun overlappingHdrControllersKeepColorModeUntilLastRestores() {
        val controller = Robolectric.buildActivity(Activity::class.java).create()
        val window = controller.get().window
        val initialColorMode = window.colorMode
        val initialFormat = window.attributes.format

        val first = PlayerWindowHdrController(window)
        val second = PlayerWindowHdrController(window)
        try {
            first.enableHdr()
            assertEquals(ActivityInfo.COLOR_MODE_HDR, window.colorMode)
            assertEquals(PixelFormat.RGBA_1010102, window.attributes.format)
            assertNotNull(window.decorView.getTag(R.id.tag_window_hdr_lease))

            second.enableHdr()
            assertEquals(ActivityInfo.COLOR_MODE_HDR, window.colorMode)

            // 旧页销毁 restore 时不得清掉新页仍持有的 HDR 窗口配置
            first.restore()
            assertEquals(ActivityInfo.COLOR_MODE_HDR, window.colorMode)
            assertEquals(PixelFormat.RGBA_1010102, window.attributes.format)
            assertNotNull(window.decorView.getTag(R.id.tag_window_hdr_lease))

            // 最后一个持有者 restore 后完整还原初始状态
            second.restore()
            assertEquals(initialColorMode, window.colorMode)
            assertEquals(initialFormat, window.attributes.format)
            assertNull(window.decorView.getTag(R.id.tag_window_hdr_lease))
        } finally {
            first.restore()
            second.restore()
            controller.destroy()
        }
    }
}
