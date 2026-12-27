package com.aritxonly.bdfun.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.model.live.LiveAudience
import com.aritxonly.bdfun.core.model.live.LiveCard
import com.aritxonly.bdfun.core.model.live.LiveChatMessage
import com.aritxonly.bdfun.core.model.live.LiveGift
import com.aritxonly.bdfun.core.model.live.LiveRoomInfo
import com.aritxonly.teakui.navigation.TeakMorphMenuState

/** 本地定制（纯音频/画中画/离线）的展示状态，避免继续膨胀主内容参数。 */
data class LiveRoomLocalState(
    val audioOnly: Boolean = false,
    val audioOnlyFallbackActive: Boolean = false,
    val roomOffline: Boolean = false,
    val inPipMode: Boolean = false,
)

internal data class LiveRoomContent(
    val room: LiveRoomInfo,
    val messages: List<LiveChatMessage>,
    val statusText: String?,
    val qualities: List<Pair<Int, String>>,
    val currentQuality: Int,
    val roomEmotes: Map<String, String>,
    val isPlaying: Boolean,
    val danmakuEnabled: Boolean,
    val audience: LiveAudience? = null,
    val liked: Boolean = false,
    val local: LiveRoomLocalState = LiveRoomLocalState(),
)

internal data class LiveRoomPanelActions(
    val viewers: suspend (Boolean) -> LiveAudience? = { null },
    val gifts: suspend () -> List<LiveGift>? = { null },
    val more: suspend () -> List<LiveCard>? = { null },
)

internal data class LiveRoomLocalActions(
    val onToggleAudioOnly: (Boolean) -> Unit = {},
    val onEnterPip: () -> Unit = {},
    val onPlayerBoundsChanged: (android.graphics.Rect) -> Unit = {},
)

internal data class LiveRoomActions(
    val onSend: (String) -> Unit,
    val onLike: () -> Unit,
    val onBack: () -> Unit,
    val onSelectQuality: (Int) -> Unit,
    val onTogglePlay: () -> Unit,
    val onToggleDanmaku: () -> Unit,
    val onToggleFullscreen: () -> Unit,
    val onReload: () -> Unit,
    val onFollow: () -> Unit = {},
    val panels: LiveRoomPanelActions = LiveRoomPanelActions(),
    val local: LiveRoomLocalActions = LiveRoomLocalActions(),
)

internal class LiveRoomUiStateHolder {
    var settingsOpen by mutableStateOf(false)
    var danmakuSettingsOpen by mutableStateOf(false)
    /** 高能榜 / 贡献榜 / 礼物 / 更多直播面板。 */
    var panel by mutableStateOf<LivePanel?>(null)
    /** 宽屏分屏里点全屏：不转屏，只把右侧栏收起。 */
    var wideFullscreen by mutableStateOf(false)
    val sessionMute = LiveSessionMuteStateHolder()
}
internal enum class LivePanel(val title: String) {
    Online("高能榜"), Daily("今日贡献榜"), Gifts("直播间礼物"), More("更多直播")
}
internal class LiveInputStateHolder {
    var text by mutableStateOf("")
}
internal class LiveRoomRender(
    val content: LiveRoomContent,
    val actions: LiveRoomActions,
    val player: com.aritxonly.bdfun.feature.live.presentation.LiveVideoOutput?,
    val menuState: TeakMorphMenuState,
    val ui: LiveRoomUiStateHolder,
) {
    val room get() = content.room
    val messages get() = content.messages
    val statusText get() = content.statusText
    val qualities get() = content.qualities
    val currentQuality get() = content.currentQuality
    val roomEmotes get() = content.roomEmotes
    val isPlaying get() = content.isPlaying
    val danmakuEnabled get() = content.danmakuEnabled
    val audioOnly get() = content.local.audioOnly
    val audioOnlyFallbackActive get() = content.local.audioOnlyFallbackActive
    val roomOffline get() = content.local.roomOffline
    val inPipMode get() = content.local.inPipMode
    val audience get() = content.audience
    val liked get() = content.liked
    val onSend get() = actions.onSend
    val onLike get() = actions.onLike
    val onBack get() = actions.onBack
    val onSelectQuality get() = actions.onSelectQuality
    val onTogglePlay get() = actions.onTogglePlay
    val onToggleDanmaku get() = actions.onToggleDanmaku
    val onToggleFullscreen get() = actions.onToggleFullscreen
    val onReload get() = actions.onReload
    val onToggleAudioOnly get() = actions.local.onToggleAudioOnly
    val onEnterPip get() = actions.local.onEnterPip
    val onPlayerBoundsChanged get() = actions.local.onPlayerBoundsChanged
    val following get() = room.following
    val onFollow get() = actions.onFollow
    val settingsOpen get() = ui.settingsOpen || ui.danmakuSettingsOpen
    val onOpenSettings: () -> Unit = { ui.settingsOpen = true }
    val onOpenDanmakuSettings: () -> Unit = { ui.danmakuSettingsOpen = true }
}
