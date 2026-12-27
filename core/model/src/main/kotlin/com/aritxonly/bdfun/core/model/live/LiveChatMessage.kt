package com.aritxonly.bdfun.core.model.live

enum class LiveRoomStatusEvent {
    ONLINE,
    OFFLINE,
}

data class LiveChatMeta(
    val medalName: String? = null,
    val medalLevel: Int = 0,
    val medalColor: Int = 0,
    val senderUid: Long = 0L,
    val isAdmin: Boolean = false,
    val statusEvent: LiveRoomStatusEvent? = null,
)

/** 弹幕/互动区的一条消息。 */
data class LiveChatMessage(
    val id: Long,
    val kind: LiveChatKind,
    /** 发送者昵称；系统消息为空。 */
    val uname: String = "",
    val text: String = "",
    /** 昵称颜色（0xRRGGBB），null 表示用默认色。 */
    val nameColor: Long? = null,
    /** 超级留言的金额文字，例如「￥30」。 */
    val amountText: String? = null,
    /** 整条消息就是一张表情图时的图片地址。 */
    val emoteUrl: String? = null,
    /** 文内表情：token（如「[妙]」）→ 图片地址。 */
    val emotes: Map<String, String> = emptyMap(),
    /** 文内表情尺寸：token → 高（dp）。 */
    val emoteHeights: Map<String, Int> = emptyMap(),
    /** 荣耀/财富等级（旧版协议为空时为 0）。 */
    val wealthLevel: Int = 0,
    /** 粉丝牌、发送者身份与房间状态扩展字段。 */
    val meta: LiveChatMeta = LiveChatMeta(),
) {
    val medalName get() = meta.medalName
    val medalLevel get() = meta.medalLevel
    val medalColor get() = meta.medalColor
    val senderUid get() = meta.senderUid
    val isAdmin get() = meta.isAdmin
    val statusEvent get() = meta.statusEvent
}
