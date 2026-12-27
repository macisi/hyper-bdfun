package com.aritxonly.bdfun.widget

import android.app.Activity
import android.content.Intent
import com.aritxonly.bdfun.HistoryActivity
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.MainActivity
import com.aritxonly.bdfun.SpaceActivity
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.navigation.readRouteIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class SystemEntryRouterTest {
    private val launchFlags = Intent.FLAG_ACTIVITY_NEW_TASK or
        Intent.FLAG_ACTIVITY_CLEAR_TOP or
        Intent.FLAG_ACTIVITY_SINGLE_TOP

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    @Test
    fun `widget intent factories target MainActivity with route extras and launch flags`() {
        val context = RuntimeEnvironment.getApplication()

        val video = SystemEntryRouter.openVideoIntent(context, "ep9056657", 42L)
        assertEquals(SystemEntryRouter.ACTION_OPEN_WIDGET_ROUTE, video.action)
        assertEquals(MainActivity::class.java.name, video.component?.className)
        assertEquals("video", video.getStringExtra(SystemEntryRouter.EXTRA_WIDGET_ROUTE))
        assertEquals("ep9056657", video.getStringExtra(SystemEntryRouter.EXTRA_BVID))
        assertEquals(42L, video.getLongExtra(SystemEntryRouter.EXTRA_AID, 0L))
        assertEquals(launchFlags, video.flags and launchFlags)

        val space = SystemEntryRouter.openSpaceIntent(context, 88L)
        assertEquals("space", space.getStringExtra(SystemEntryRouter.EXTRA_WIDGET_ROUTE))
        assertEquals(88L, space.getLongExtra(SystemEntryRouter.EXTRA_MID, 0L))
        assertEquals(launchFlags, space.flags and launchFlags)

        val live = SystemEntryRouter.openLiveRoomIntent(context, 777L)
        assertEquals("live_room", live.getStringExtra(SystemEntryRouter.EXTRA_WIDGET_ROUTE))
        assertEquals(777L, live.getLongExtra(SystemEntryRouter.EXTRA_ROOM_ID, 0L))
        assertEquals(launchFlags, live.flags and launchFlags)
    }

    @Test
    fun `widget video route opens VideoActivity and restores placeholder episode id`() {
        val activity = activity()
        val intent = SystemEntryRouter.openVideoIntent(activity, "ep9056657", 77L)

        assertTrue(SystemEntryRouter.handle(activity, intent))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(VideoActivity::class.java.name, started.component?.className)
        val route = readRouteIntent(started) as? Route.Video
        assertNotNull(route)
        assertEquals("ep9056657", route?.bvid)
        assertEquals(77L, route?.aid)
        assertEquals(9056657L, route?.epId)
        assertEquals(0L, route?.seekMs)
        assertNull(route?.snapshot)
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun `widget space route opens SpaceActivity with mid`() {
        val activity = activity()

        assertTrue(SystemEntryRouter.handle(activity, SystemEntryRouter.openSpaceIntent(activity, 88L)))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(SpaceActivity::class.java.name, started.component?.className)
        assertEquals(Route.Space(mid = 88L), readRouteIntent(started))
    }

    @Test
    fun `widget live room route opens LiveRoomActivity with room id`() {
        val activity = activity()

        assertTrue(SystemEntryRouter.handle(activity, SystemEntryRouter.openLiveRoomIntent(activity, 777L)))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(LiveRoomActivity::class.java.name, started.component?.className)
        assertEquals(777L, started.getLongExtra(LiveRoomActivity.EXTRA_ROOM_ID, 0L))
    }

    @Test
    fun `invalid widget payloads return false without starting an activity`() {
        val activity = activity()
        val invalid = listOf(
            SystemEntryRouter.openVideoIntent(activity, "  ", 0L),
            SystemEntryRouter.openSpaceIntent(activity, 0L),
            SystemEntryRouter.openLiveRoomIntent(activity, 0L),
            Intent(activity, MainActivity::class.java)
                .setAction(SystemEntryRouter.ACTION_OPEN_WIDGET_ROUTE)
                .putExtra(SystemEntryRouter.EXTRA_WIDGET_ROUTE, "unknown"),
            Intent(activity, MainActivity::class.java),
        )

        invalid.forEach { intent ->
            assertFalse(SystemEntryRouter.handle(activity, intent))
            assertNull(shadowOf(activity).nextStartedActivity)
        }
        assertFalse(SystemEntryRouter.handle(activity, null))
    }

    @Test
    fun `history shortcut starts HistoryActivity`() {
        val activity = activity()
        val intent = Intent(activity, MainActivity::class.java)
            .setAction(SystemEntryRouter.ACTION_SHORTCUT)
            .putExtra(SystemEntryRouter.EXTRA_SHORTCUT_TARGET, "history")

        assertTrue(SystemEntryRouter.handle(activity, intent))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(HistoryActivity::class.java.name, started.component?.className)
    }
}
