package com.aritxonly.bdfun.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.HistoryActivity
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.MainActivity
import com.aritxonly.bdfun.MainTabShortcut
import com.aritxonly.bdfun.WatchLaterActivity
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.videoRoute

/** HyperOS 4 桌面快捷方式与小组件统一入口路由（全部经导出宿主 MainActivity 转发）。 */
internal object SystemEntryRouter {
    const val ACTION_SHORTCUT = "com.aritxonly.bdfun.action.SHORTCUT"
    const val EXTRA_SHORTCUT_TARGET = "shortcut_target"

    const val ACTION_OPEN_WIDGET_ROUTE = "com.aritxonly.bdfun.action.OPEN_WIDGET_ROUTE"
    const val EXTRA_WIDGET_ROUTE = "widget_route"
    const val EXTRA_ROOM_ID = "widget_room_id"
    const val EXTRA_BVID = "widget_bvid"
    const val EXTRA_AID = "widget_aid"
    const val EXTRA_MID = "widget_mid"

    fun isSystemEntryIntent(intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        return action == ACTION_SHORTCUT || action == ACTION_OPEN_WIDGET_ROUTE
    }

    fun handle(activity: Activity, intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        return when (action) {
            ACTION_SHORTCUT -> handleShortcut(activity, intent.getStringExtra(EXTRA_SHORTCUT_TARGET))
            ACTION_OPEN_WIDGET_ROUTE -> handleWidgetRoute(activity, intent)
            else -> false
        }
    }

    private fun handleShortcut(activity: Activity, target: String?): Boolean = when (target) {
        "search" -> {
            AppGraph.mainTabRequests.request(MainTabShortcut.SEARCH)
            true
        }
        "live" -> {
            AppGraph.mainTabRequests.request(MainTabShortcut.LIVE)
            true
        }
        "home" -> {
            AppGraph.mainTabRequests.request(MainTabShortcut.HOME)
            true
        }
        "watch_later" -> {
            activity.startActivity(Intent(activity, WatchLaterActivity::class.java))
            true
        }
        "history" -> {
            activity.startActivity(Intent(activity, HistoryActivity::class.java))
            true
        }
        else -> false
    }

    private fun handleWidgetRoute(activity: Activity, intent: Intent): Boolean =
        when (intent.getStringExtra(EXTRA_WIDGET_ROUTE)) {
            "live_room" -> {
                val roomId = intent.getLongExtra(EXTRA_ROOM_ID, 0L)
                if (roomId > 0L) {
                    activity.startActivity(
                        Intent(activity, LiveRoomActivity::class.java)
                            .putExtra(LiveRoomActivity.EXTRA_ROOM_ID, roomId),
                    )
                    true
                } else {
                    false
                }
            }
            "video" -> {
                val bvid = intent.getStringExtra(EXTRA_BVID).orEmpty()
                val aid = intent.getLongExtra(EXTRA_AID, 0L)
                if (bvid.isNotBlank() || aid > 0L) {
                    activity.startActivity(createRouteIntent(activity, videoRoute(bvid = bvid, aid = aid)))
                    true
                } else {
                    false
                }
            }
            "space" -> {
                val mid = intent.getLongExtra(EXTRA_MID, 0L)
                if (mid > 0L) {
                    activity.startActivity(createRouteIntent(activity, Route.Space(mid = mid)))
                    true
                } else {
                    false
                }
            }
            else -> false
        }

    fun mainShortcutIntent(context: Context, target: String): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_SHORTCUT
            putExtra(EXTRA_SHORTCUT_TARGET, target)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

    fun openLiveRoomIntent(context: Context, roomId: Long): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_WIDGET_ROUTE
            putExtra(EXTRA_WIDGET_ROUTE, "live_room")
            putExtra(EXTRA_ROOM_ID, roomId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

    fun openVideoIntent(context: Context, bvid: String, aid: Long = 0L): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_WIDGET_ROUTE
            putExtra(EXTRA_WIDGET_ROUTE, "video")
            putExtra(EXTRA_BVID, bvid)
            putExtra(EXTRA_AID, aid)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

    fun openSpaceIntent(context: Context, mid: Long): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_WIDGET_ROUTE
            putExtra(EXTRA_WIDGET_ROUTE, "space")
            putExtra(EXTRA_MID, mid)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
}
