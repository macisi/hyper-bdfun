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
        val talkerId = route?.talkerId ?: intent?.getLongExtra("talker_id", 0L) ?: 0L
        if (route == null && !intent.hasExtra("talker_id")) {
            finishForMissingRoute("会话标识")
            return
        }
        val sessionType = route?.sessionType ?: intent?.getIntExtra("session_type", 1) ?: 1
        val name = (route?.name ?: intent?.getStringExtra("name")).orEmpty().ifBlank { "私信" }
        val avatar = (route?.avatar ?: intent?.getStringExtra("avatar")).orEmpty()
        com.aritxonly.bdfun.data.LogCollector.record(
            "CHAT",
            "open talker=$talkerId type=$sessionType name=$name",
        )
        val sessionId = (route?.sessionId ?: intent?.getStringExtra("session_id")).orEmpty()
            .ifBlank { "${sessionType}_${talkerId}" }
        val session = MessageSession(
            id = sessionId,
            talkerId = talkerId,
            sessionType = sessionType,
            name = name,
            avatar = avatar,
            preview = "",
            time = 0L,
            unread = route?.unread ?: intent?.getIntExtra("unread", 0) ?: 0,
            isSystem = false,
            maxSeqno = route?.maxSeqno ?: intent?.getLongExtra("max_seqno", 0L) ?: 0L,
        )
        setContent {
            PrivateChatRoot(session = session)
        }
    }
}
