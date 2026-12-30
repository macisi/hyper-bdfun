package com.aritxonly.bdfun

import android.os.Bundle
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.ui.MessageDetailScreen
import com.aritxonly.bdfun.ui.MessageFeedKind

/** 「回复与@」「收到喜欢」「新增粉丝」的二级消息页。 */
class MessageDetailActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = readRouteIntent(intent) as? Route.MessageDetail
            ?: run {
                finishForMissingRoute("消息类型")
                return
            }
        val kind = when (route.kind) {
            "like" -> MessageFeedKind.Like
            "fans" -> MessageFeedKind.Fans
            "system" -> MessageFeedKind.System
            else -> MessageFeedKind.Reply
        }
        setContent {
            MessageDetailScreen(
                kind = kind,
                onBack = ::finish,
                initialTab = if (route.kind == "at") 2 else 0,
            )
        }
    }
}
