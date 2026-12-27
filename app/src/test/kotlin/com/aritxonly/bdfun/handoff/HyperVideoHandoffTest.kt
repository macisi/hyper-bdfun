package com.aritxonly.bdfun.handoff

import android.app.Activity
import android.content.Intent
import android.os.PersistableBundle
import com.aritxonly.bdfun.core.domain.VideoHandoffKeys
import com.aritxonly.bdfun.core.domain.VideoHandoffPayload
import com.aritxonly.bdfun.core.navigation.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HyperVideoHandoffTest {
    @Test
    fun `enableVideoActivityHandoff is safe no-op on sdk 33`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        enableVideoActivityHandoff(activity)
    }

    @Test
    fun `buildVideoHandoffActivityData returns null safely on sdk 33 and invalid payload`() {
        val context = RuntimeEnvironment.getApplication()
        val valid = VideoHandoffPayload(
            bvid = "BV1xx411c7mD",
            aid = 170001L,
            cid = 223344L,
            positionMs = 15_000L,
            title = "Demo",
        )
        assertNull(buildVideoHandoffActivityData(context, valid))
        assertNull(buildVideoHandoffActivityData(context, VideoHandoffPayload()))
    }

    @Test
    fun `readVideoHandoffRoute parses flat extras and PersistableBundle`() {
        val flatIntent = Intent().apply {
            putExtra(VideoHandoffKeys.EXTRA_BVID, " BV1ab411c7mD ")
            putExtra(VideoHandoffKeys.EXTRA_AID, 123L)
            putExtra(VideoHandoffKeys.EXTRA_CID, 456L)
            putExtra(VideoHandoffKeys.EXTRA_POSITION_MS, 25_500L)
            putExtra(VideoHandoffKeys.EXTRA_TITLE, "Flat Title")
        }
        val flat = readVideoHandoffRoute(flatIntent)
        assertNotNull(flat)
        assertEquals("BV1ab411c7mD", flat?.bvid)
        assertEquals(123L, flat?.aid)
        assertEquals(456L, flat?.cid)
        assertEquals(25_500L, flat?.positionMs)
        assertEquals("Flat Title", flat?.title)

        val bundle = PersistableBundle().apply {
            putString(VideoHandoffKeys.EXTRA_BVID, "BV1cd411c7mD")
            putLong(VideoHandoffKeys.EXTRA_AID, 789L)
            putLong(VideoHandoffKeys.EXTRA_CID, 1011L)
            putLong(VideoHandoffKeys.EXTRA_POSITION_MS, 42_000L)
            putString(VideoHandoffKeys.EXTRA_TITLE, "Bundle Title")
        }
        val bundleIntent = Intent().putExtra(VideoHandoffKeys.EXTRA_HANDOFF_BUNDLE, bundle)
        val parsed = readVideoHandoffRoute(bundleIntent)
        assertNotNull(parsed)
        assertEquals("BV1cd411c7mD", parsed?.bvid)
        assertEquals(42_000L, parsed?.positionMs)
        assertEquals("Bundle Title", parsed?.title)
    }

    @Test
    fun `readVideoHandoffRoute returns null for empty or invalid intent`() {
        assertNull(readVideoHandoffRoute(null))
        assertNull(readVideoHandoffRoute(Intent()))
        assertNull(readVideoHandoffRoute(Intent().putExtra(VideoHandoffKeys.EXTRA_BVID, "   ")))
    }

    @Test
    fun `resolveVideoHandoffRoute preserves existing route and falls back to handoff extras`() {
        val existing = Route.Video(bvid = "BV1existing", aid = 1L, seekMs = 5000L)
        val intent = Intent().putExtra(VideoHandoffKeys.EXTRA_BVID, "BV1handoff")
            .putExtra(VideoHandoffKeys.EXTRA_POSITION_MS, 9000L)
        assertEquals(existing, resolveVideoHandoffRoute(intent, existing))

        val resolved = resolveVideoHandoffRoute(intent, null)
        assertNotNull(resolved)
        assertEquals("BV1handoff", resolved?.bvid)
        assertEquals(9000L, resolved?.seekMs)
    }

    @Test
    fun `resolveVideoHandoffRoute recovers episode id from synthetic bvid`() {
        val intent = Intent().putExtra(VideoHandoffKeys.EXTRA_BVID, "ep9056657")
            .putExtra(VideoHandoffKeys.EXTRA_POSITION_MS, 9000L)

        val resolved = resolveVideoHandoffRoute(intent, null)

        assertNotNull(resolved)
        assertEquals("ep9056657", resolved?.bvid)
        assertEquals(9056657L, resolved?.epId)
        assertEquals(9000L, resolved?.seekMs)
        assertNull(resolved?.snapshot)
    }
}
