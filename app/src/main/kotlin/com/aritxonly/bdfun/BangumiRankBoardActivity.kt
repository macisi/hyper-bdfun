package com.aritxonly.bdfun

import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.model.pgc.BangumiRankTab
import com.aritxonly.bdfun.core.model.pgc.PgcRankChannel
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.presentation.pgc.BangumiRankBoardScreen
import com.aritxonly.bdfun.presentation.pgc.rememberBangumiOpener
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.TeakActivityScaffold

/**
 * 单榜全量页（「查看更多」的目标）。对齐官方：排行榜是独立页面，参数是 rank_id + oid。
 * 入参走 Intent 显式传，不写 AppGraph.pendingXxx。
 */
class BangumiRankBoardActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = (readRouteIntent(intent) as? Route.BangumiRankBoard)
            ?.takeIf { it.rankId > 0L && it.oid.isNotBlank() }
            ?: run {
                finishForMissingRoute("排行榜参数")
                return
            }
        val title = route.title.ifBlank { "排行榜" }
        val settings = AppGraph.settings
        val holder = AppGraph.bangumiRankBoardState(route.rankId, route.oid, title, route.channel)
        setContent {
            val boardUi by holder.state.collectAsStateWithLifecycle()
            val activeTitle = boardUi.activeTab?.title?.takeIf { it.isNotBlank() } ?: title
            TeakActivityScaffold(
                settings = settings,
                onBack = { finish() },
                options = ActivityPageOptions(title = activeTitle, limitContentWidth = false),
            ) {
                BangumiRankBoardScreen(
                    holder = holder,
                    fallbackTitle = title,
                    onOpenSeason = rememberBangumiOpener(this),
                )
            }
        }
    }

    companion object {
        fun open(
            context: Context,
            tab: BangumiRankTab,
            title: String = tab.title,
            channel: PgcRankChannel = PgcRankChannel.None,
        ) {
            context.startActivity(
                createRouteIntent(
                    context,
                    Route.BangumiRankBoard(
                        rankId = tab.rankId,
                        oid = tab.oid,
                        title = title,
                        channel = channel,
                    ),
                ),
            )
        }
    }
}
