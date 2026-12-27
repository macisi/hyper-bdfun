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
    title = "直播间",
    uname = "",
    // 房间资料没加载出来时不带假的主播 UID，避免把点赞/关注提交到错误的人。
    uid = 0L,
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
