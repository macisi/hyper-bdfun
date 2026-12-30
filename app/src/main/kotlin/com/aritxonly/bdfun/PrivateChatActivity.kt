package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import android.os.Bundle
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.data.MessageSession

class PrivateChatActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = readRouteIntent(intent) as? com.aritxonly.bdfun.core.navigation.Route.PrivateChat
            ?: run {
                finishForMissingRoute("会话标识")
                return
            }
        val talkerId = route.talkerId
        val sessionType = route.sessionType
        val name = route.name.ifBlank { "私信" }
        val avatar = route.avatar
        com.aritxonly.bdfun.data.LogCollector.record(
            "CHAT",
            "open talker=$talkerId type=$sessionType name=$name",
        )
        val sessionId = route.sessionId.ifBlank { "${sessionType}_${talkerId}" }
        val session = MessageSession(
            id = sessionId,
            talkerId = talkerId,
            sessionType = sessionType,
            name = name,
            avatar = avatar,
            preview = "",
            time = 0L,
            unread = route.unread,
            isSystem = false,
            maxSeqno = route.maxSeqno,
        )
        setContent {
            PrivateChatRoot(session = session)
        }
    }
}
