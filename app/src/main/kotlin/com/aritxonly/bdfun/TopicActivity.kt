package com.aritxonly.bdfun

import android.os.Bundle
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.ui.PhotoViewerRoot
import com.aritxonly.bdfun.ui.syncSystemBarIcons
import com.aritxonly.teakui.navigation.TeakMorphMenuProvider

/**
 * 话题详情页：展示话题头图、简介、统计、`热门 / 最新` 排序与复用 [com.aritxonly.bdfun.ui.FeedCard] 的动态信息流。
 */
class TopicActivity : BdFunActivity() {
    override val managesEdgeToEdge = true

    private fun syncStatusBarIcons() {
        syncSystemBarIcons(usesAppDarkTheme())
    }

    override fun onResume() {
        super.onResume()
        syncStatusBarIcons()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) syncStatusBarIcons()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyHyperEdgeToEdge(darkStatusBar = true)
        syncStatusBarIcons()
        val route = readRouteIntent(intent) as? Route.Topic
        if (route == null || route.topicId <= 0L) {
            finishForMissingRoute("话题信息")
            return
        }
        setContent {
            val holder = remember(route.topicId) {
                AppGraph.topicStateHolder(route.topicId, route.topicName)
            }
            TeakMorphMenuProvider {
                PhotoViewerRoot(animationsEnabled = AppGraph.settings.animationsEnabled) {
                    TopicScreen(
                        holder = holder,
                        settings = AppGraph.settings,
                        onBack = { finish() },
                    )
                }
            }
        }
    }
}
