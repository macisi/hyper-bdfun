package com.aritxonly.bdfun.navigation

import android.content.Context
import android.content.Intent
import com.aritxonly.bdfun.BangumiRankBoardActivity
import com.aritxonly.bdfun.FeedDetailActivity
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.MessageDetailActivity
import com.aritxonly.bdfun.MessageInboxActivity
import com.aritxonly.bdfun.MessageToolsActivity
import com.aritxonly.bdfun.MineListActivity
import com.aritxonly.bdfun.PgcFollowActivity
import com.aritxonly.bdfun.PrivateChatActivity
import com.aritxonly.bdfun.RelationActivity
import com.aritxonly.bdfun.SpaceActivity
import com.aritxonly.bdfun.TermsActivity
import com.aritxonly.bdfun.UpdateActivity
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.infra.storage.RouteJsonCodec

/** Activity 自己持有 Intent 快照，叠开页面与进程重建不共享传参槽。 */
private const val EXTRA_ROUTE = "com.aritxonly.bdfun.ROUTE"

internal fun createRouteIntent(context: Context, route: Route): Intent {
    val target = when (route) {
        is Route.MessageInbox -> MessageInboxActivity::class.java
        is Route.MessageTools -> MessageToolsActivity::class.java
        is Route.Video -> VideoActivity::class.java
        is Route.Space -> SpaceActivity::class.java
        is Route.Feed -> FeedDetailActivity::class.java
        is Route.PrivateChat -> PrivateChatActivity::class.java
        is Route.LiveRoom -> LiveRoomActivity::class.java
        is Route.PgcFollow -> PgcFollowActivity::class.java
        is Route.Relation -> RelationActivity::class.java
        is Route.BangumiRankBoard -> BangumiRankBoardActivity::class.java
        is Route.MessageDetail -> MessageDetailActivity::class.java
        is Route.MineList -> MineListActivity::class.java
        is Route.Terms -> TermsActivity::class.java
        is Route.Update -> UpdateActivity::class.java
    }
    return Intent(context, target).writeRoute(route).apply {
        // fromVideoPage 在一镜到底与浏览栈返回期间会被运行时原地改写，保留为顶层运行态标志。
        if (route is Route.Video) {
            putExtra("fromVideoPage", route.fromVideoPage)
        }
    }
}

internal fun Intent.writeRoute(route: Route): Intent =
    putExtra(EXTRA_ROUTE, RouteJsonCodec().encode(route))

internal fun readRouteIntent(intent: Intent): Route? = intent.getStringExtra(EXTRA_ROUTE)?.let(RouteJsonCodec()::decode)

/** 非法入口保留原关闭行为，同时让用户知道原因，而不是看到页面一闪而过。 */
internal fun android.app.Activity.finishForMissingRoute(argument: String) {
    android.widget.Toast.makeText(this, "缺少$argument，无法打开页面", android.widget.Toast.LENGTH_LONG).show()
    finish()
}
