package com.aritxonly.bdfun.ui

import androidx.compose.runtime.mutableFloatStateOf
import com.aritxonly.bdfun.core.application.ListenContinuationCoordinator
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.application.createStandaloneListenContinuationCoordinator
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenModeInput
import com.aritxonly.bdfun.core.domain.ListenTrackKey
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.SleepTimerState
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.exp

/** 听视频/听歌封面样式：标准圆角专辑封面 vs 旋转黑胶唱片。 */
enum class AudioCoverStyle {
    Album,
    Vinyl,
}

/** 进程内旋转角度状态持有者，半屏↔全屏切换时不重置唱片相位。 */
class AudioVinylMotionStateHolder {
    val rotationDeg = mutableFloatStateOf(0f)
    val velocityDegPerSec = mutableFloatStateOf(0f)

    fun stepFrame(dtSec: Float, playing: Boolean, motionEnabled: Boolean) {
        if (!motionEnabled) {
            velocityDegPerSec.floatValue = 0f
            return
        }
        val clampedDt = dtSec.coerceIn(0f, 0.05f)
        val targetVelocity = if (playing) 18f else 0f
        val rate = if (playing) 4.5f else 5.2f
        val alpha = 1f - exp((-rate * clampedDt).toDouble()).toFloat()
        val nextVelocity = velocityDegPerSec.floatValue + (targetVelocity - velocityDegPerSec.floatValue) * alpha
        velocityDegPerSec.floatValue = if (!playing && nextVelocity < 0.05f) 0f else nextVelocity
        rotationDeg.floatValue = (rotationDeg.floatValue + velocityDegPerSec.floatValue * clampedDt) % 360f
    }
}

/** 进程级睡眠定时端口。 */
class AudioSleepTimerPort(
    val state: StateFlow<SleepTimerState> = MutableStateFlow(SleepTimerState()),
    val setCountdown: (Long) -> Unit = {},
    val setMode: (SleepTimerMode, Long) -> Unit = { _, _ -> },
    val clear: () -> Unit = {},
    val consumeTrackEndStop: (hasNextPart: Boolean) -> Boolean = { false },
)

/** 收藏夹歌单读取、置顶与一键替换队列端口。 */
class AudioFavoritePlaylistPort(
    val loadFavoriteFolders: suspend () -> Outcome<List<FavoriteFolder>> = { Outcome.Success(emptyList()) },
    val loadFolderVideos: suspend (folderId: Long, page: Int) -> Outcome<Pair<List<VideoItem>, Boolean>> =
        { _, _ -> Outcome.Success(emptyList<VideoItem>() to false) },
    val pinnedFolderIds: StateFlow<Set<Long>> = MutableStateFlow(emptySet()),
    val togglePinFolder: (folderId: Long) -> Unit = {},
    val launchFolderPlaylist: (FavoriteFolder, List<VideoItem>) -> VideoItem? = { _, _ -> null },
)

/** 听音乐会话显式列表选择端口。 */
class AudioListenScopePort(
    val selection: StateFlow<ListenListSelection> = MutableStateFlow(ListenListSelection.Auto),
    val selectScope: (ListenListSelection) -> Unit = {},
    val clearScope: () -> Unit = {},
    val reconcileScope: (bvid: String, collectionId: String?, status: ListenCollectionLoadStatus) -> Unit = { _, _, _ -> },
)

/** 纯音频下一曲预取请求参数，保持端口签名紧凑。 */
data class AudioPreloadRequest(
    val detail: com.aritxonly.bdfun.core.model.video.VideoDetail?,
    val bvid: String,
    val cid: Long,
    val mode: ListenModeInput,
    val explicitSelection: ListenListSelection = ListenListSelection.Auto,
    val requestedQualityId: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

/** 队列编辑、随机播放、收藏夹歌单加载与跨稿件续播端口。 */
class AudioQueuePort(
    val toggleShuffle: () -> Boolean = { false },
    val moveItem: (from: Int, to: Int) -> Boolean = { _, _ -> false },
    val removeAt: (index: Int) -> Boolean = { false },
    val playAt: (index: Int) -> VideoItem? = { null },
    val commitTarget: (key: ListenTrackKey, preferredIndex: Int) -> VideoItem? = { _, _ -> null },
    val next: (loopList: Boolean) -> VideoItem? = { null },
    val previous: (loopList: Boolean) -> VideoItem? = { null },
    val favorites: AudioFavoritePlaylistPort = AudioFavoritePlaylistPort(),
    val requestNextEntryAudioOnly: () -> Unit = {},
    val consumeNextEntryAudioOnly: () -> Boolean = { false },
    val scope: AudioListenScopePort = AudioListenScopePort(),
)

/** 封面风格偏好与下一首音频预加载端口。 */
class AudioVisualPort(
    val coverStyle: StateFlow<AudioCoverStyle> = MutableStateFlow(AudioCoverStyle.Vinyl),
    val setCoverStyle: (AudioCoverStyle) -> Unit = {},
    val preloadNextAudio: (suspend (AudioPreloadRequest) -> Unit)? = null,
)

/** 挂在 PlayerEnginePorts 上的听视频能力集合。 */
class PlayerListenPorts(
    val sleepTimer: AudioSleepTimerPort = AudioSleepTimerPort(),
    val queue: AudioQueuePort = AudioQueuePort(),
    val visuals: AudioVisualPort = AudioVisualPort(),
    val continuation: ListenContinuationCoordinator = createStandaloneListenContinuationCoordinator(),
)

/** 听音乐/换集加载失败时直接在播放器层呈现的重试条。 */
data class ListenRetryBanner(
    val message: String,
    val onRetry: () -> Unit,
    val fallbackLabel: String? = null,
    val onFallback: (() -> Unit)? = null,
)

/** 听视频 UI 快照与覆盖层开关，避免半屏/全屏函数参数超上限。 */
data class AudioListenUi(
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val queueState: PlaybackQueueState = PlaybackQueueState(),
    val coverStyle: AudioCoverStyle = AudioCoverStyle.Vinyl,
    val vinylMotion: AudioVinylMotionStateHolder = AudioVinylMotionStateHolder(),
    val muxedOnlyFallback: Boolean = false,
    val queueDrawerOpen: Boolean = false,
    val sleepTimerSheetOpen: Boolean = false,
    val onQueueDrawerOpenChanged: (Boolean) -> Unit = {},
    val onSleepTimerSheetOpenChanged: (Boolean) -> Unit = {},
    val listenPorts: PlayerListenPorts = PlayerListenPorts(),
    val onOpenQueueVideo: (VideoItem) -> Boolean = { false },
    val explicitSelection: ListenListSelection = ListenListSelection.Auto,
)
