package com.aritxonly.bdfun.feature.live.application

import com.aritxonly.bdfun.core.model.live.*

internal data class LiveRoomContentState(
    val room: LiveRoomInfo? = null, val roomId: Long = 0,
    val qualities: List<Pair<Int, String>> = emptyList(), val emotes: Map<String, String> = emptyMap(),
)
internal data class LiveTransportState(
    val url: String? = null, val error: String? = null, val quality: Int = 10000,
    val playing: Boolean = true, val danmakuEnabled: Boolean = true, val reloadTick: Int = 0,
    val audioOnly: Boolean = false, val audioOnlyFallbackActive: Boolean = false,
    val roomOffline: Boolean = false,
)
internal data class LiveRoomState(
    val content: LiveRoomContentState = LiveRoomContentState(), val playback: LiveTransportState = LiveTransportState(),
    val audience: LiveAudience? = null,
    val messages: List<LiveChatMessage> = emptyList(), val danmakuConnected: Boolean = false,
)

/** 一次分配生成新窗口，不修改已发布的列表。重复 ID 以最新一条为准。 */
internal fun appendLiveMessage(history: List<LiveChatMessage>, message: LiveChatMessage): List<LiveChatMessage> {
    val next = ArrayList<LiveChatMessage>(minOf(300, history.size + 1))
    for (old in history) if (old.id != message.id) next.add(old)
    if (next.size >= 300) next.subList(0, next.size - 299).clear()
    next.add(message)
    return next
}
