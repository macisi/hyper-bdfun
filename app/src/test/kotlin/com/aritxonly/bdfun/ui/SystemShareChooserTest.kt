package com.aritxonly.bdfun.ui

import android.content.ClipboardManager
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class SystemShareChooserTest {
    @Test
    fun buildsChooserIntentSafelyOnSdk33() {
        val context = RuntimeEnvironment.getApplication()
        val chooser = buildSystemShareChooserIntent(
            context,
            "视频标题 https://www.bilibili.com/video/BV1xx411c7mD",
        )
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val target = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(target)
        assertEquals("视频标题 https://www.bilibili.com/video/BV1xx411c7mD", target?.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun receiverCopiesPayloadToClipboard() {
        val context = RuntimeEnvironment.getApplication()
        val receiver = ShareChooserActionReceiver()
        val intent = Intent(context, ShareChooserActionReceiver::class.java).apply {
            action = ACTION_SHARE_CHOOSER_COPY
            putExtra(EXTRA_SHARE_COPY_TEXT, "BV1xx411c7mD")
            putExtra(EXTRA_SHARE_TOAST_MESSAGE, "已复制 BV1xx411c7mD")
        }
        receiver.onReceive(context, intent)
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val clipText = clipboard?.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals("BV1xx411c7mD", clipText)
    }
}
