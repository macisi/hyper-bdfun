package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.core.domain.DanmakuSettings
import com.aritxonly.bdfun.core.domain.LiveDanmakuConnection
import com.aritxonly.bdfun.core.domain.LivePlayback
import com.aritxonly.bdfun.core.model.live.LiveChatKind
import com.aritxonly.bdfun.core.model.live.LiveRoomInfo
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.feature.live.application.LiveReadAccess
import com.aritxonly.bdfun.feature.live.application.LiveRoomStateHolder
import kotlinx.coroutines.CoroutineScope

/** main的离线/未开播回退，按页面创建，不保存全局可变状态。 */
internal fun liveFallbackRoom() = LiveRoomInfo(
    roomId = 7734200L,
    title = "随便聊聊，顺便看看新版本做得怎么样了",
    uname = "阿茶Teak",
    uid = 946974L,
    onlineText = "1.2 万",
    areaText = "虚拟日常",
    following = false,
)

internal fun createLiveRoomStateHolder(
    id: Long,
    liveReads: LiveReadAccess,
    connection: LiveDanmakuConnection,
    playback: LivePlayback,
    scope: CoroutineScope,
    settings: DanmakuSettings,
    currentUid: () -> Long,
) = LiveRoomStateHolder(
    requestedRoomId = id,
    fallback = liveFallbackRoom(),
    access = liveReads,
    connection = connection,
    playback = playback,
    scope = scope,
    currentUid = currentUid,
    log = { LogCollector.record("LIVE", it) },
    messageFilter = { message ->
        val blockedEnter = settings.liveBlockEnter && message.kind == LiveChatKind.SYSTEM && message.statusEvent == null
        val blockedGift = settings.liveBlockGift && message.kind == LiveChatKind.GIFT
        !blockedEnter && !blockedGift
    },
)
