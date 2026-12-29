package com.aritxonly.bdfun.navigation

import android.content.Intent
import com.aritxonly.bdfun.FeedDetailActivity
import com.aritxonly.bdfun.MessageInboxActivity
import com.aritxonly.bdfun.MessageToolsActivity
import com.aritxonly.bdfun.PrivateChatActivity
import com.aritxonly.bdfun.SpaceActivity
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.model.video.VideoDimension
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.core.navigation.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class RouteIntentsTest {
    @Test
    fun `every route type maps to its activity and survives the intent snapshot`() {
        val context = RuntimeEnvironment.getApplication()
        val cases: List<Pair<Route, Class<*>>> = listOf(
            Route.MessageInbox(pageType = 1, title = "收件箱") to MessageInboxActivity::class.java,
            Route.MessageTools(kind = "like") to MessageToolsActivity::class.java,
            Route.Video(bvid = "BV1xx") to VideoActivity::class.java,
            Route.Space(mid = 42L) to SpaceActivity::class.java,
            Route.Feed(id = "dyn-1") to FeedDetailActivity::class.java,
            Route.PrivateChat(talkerId = 99L, name = "UP") to PrivateChatActivity::class.java,
        )

        cases.forEach { (route, expected) ->
            val intent = createRouteIntent(context, route)
            assertEquals(expected.name, intent.component?.className)
            assertEquals(route, readRouteIntent(intent))
        }
    }

    @Test
    fun `video intent round trip preserves episode comment seek and snapshot fields`() {
        val context = RuntimeEnvironment.getApplication()
        val snapshot = VideoItem(
            bvid = "ep9056657", aid = 42L, title = "番剧", cover = "cover", ownerName = "UP",
            ownerFace = "", ownerMid = 7L, play = 1L, danmaku = 2L, duration = 100, pubdate = 3L,
            extras = VideoItemExtras(
                recommendationEpisodeId = 9056657L,
                startPosition = com.aritxonly.bdfun.core.model.video.VideoStartPosition(8000L),
                videoDimension = VideoDimension(1080, 1920),
            ),
        )
        val route = Route.Video(
            bvid = snapshot.bvid,
            aid = snapshot.aid,
            snapshot = snapshot,
            fromVideoPage = true,
            commentRoot = 101L,
            commentTarget = 102L,
            seekMs = 3000L,
            epId = 9056657L,
            seasonId = 43161L,
        )

        val intent = createRouteIntent(context, route)

        assertEquals(VideoActivity::class.java.name, intent.component?.className)
        assertTrue(intent.getBooleanExtra("fromVideoPage", false))
        assertEquals("ep9056657", intent.getStringExtra("bvid"))
        assertEquals(42L, intent.getLongExtra("aid", 0L))
        assertEquals(route, readRouteIntent(intent))
    }

    @Test
    fun `readRouteIntent returns null for missing or malformed snapshot`() {
        val context = RuntimeEnvironment.getApplication()

        assertNull(readRouteIntent(Intent(context, VideoActivity::class.java)))
        assertNull(
            readRouteIntent(
                Intent(context, VideoActivity::class.java)
                    .putExtra("com.aritxonly.bdfun.ROUTE", "broken"),
            ),
        )
    }
}
