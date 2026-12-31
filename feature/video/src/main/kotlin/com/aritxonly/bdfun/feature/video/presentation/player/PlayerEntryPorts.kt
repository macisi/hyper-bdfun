package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment
import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlayerPageLifecycle
import com.aritxonly.bdfun.core.application.ReclaimedPlayback
import com.aritxonly.bdfun.core.domain.PlaybackProgressRepository
import com.aritxonly.bdfun.feature.video.application.CompatibilityStreamResolver
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

val LocalVideoExitLogger = staticCompositionLocalOf<((String, String) -> Unit)?> { null }

class PlayerEngineSettings(
    val backgroundPlay: () -> Boolean,
    val continueAfterVideoExit: () -> Boolean,
    val boostDefaultSpeed: () -> Float, val autoPlay: () -> Boolean,
    val resumePlayback: () -> Boolean, val autoPlayNextChanged: (Boolean) -> Unit,
    val loopModeChanged: (Int) -> Unit,
    val defaultAudioPreference: () -> com.aritxonly.bdfun.core.domain.PlaybackAudioPreference =
        { com.aritxonly.bdfun.core.domain.PlaybackAudioPreference.Auto },
    val pipDanmaku: () -> Boolean = { true },
)
class PlayerEnginePorts(
    val page: PlayerPageHost,
    val background: ForegroundPlaybackAttachment,
    val progress: PlaybackProgressRepository,
    val pageLifecycle: PlayerPageLifecycle,
    val adoptToBackground: (PlaybackController, HandedOffPlaybackState) -> Unit,
    val diagnostics: PlayerDiagnostics,
    val settings: PlayerEngineSettings,
    val listen: PlayerListenPorts = PlayerListenPorts(),
    val reclaim: (bvid: String) -> ReclaimedPlayback? = { null },
    val compatibilityStream: CompatibilityStreamResolver = CompatibilityStreamResolver { null },
)

/** 原remember初始化键和读取时机由入口保留，app只提供既有平台和设置接线。 */
class PlayerEntryPorts(
    val createPlayback: () -> VideoPlaybackPlatform,
    val tracking: () -> com.aritxonly.bdfun.feature.video.application.PlaybackTrackingStateHolder,
    val defaultSpeed: () -> Float, val autoPlayNext: () -> Boolean,
    /** 上次的循环播放模式：新视频/新页面沿用，不再回到「不循环」。 */
    val loopMode: () -> Int,
    val sponsorSkipMode: () -> Int, val danmakuOn: () -> Boolean,
    val bluetoothLatency: @Composable () -> Int,
    val engine: PlayerEnginePorts,
    val render: @Composable (VideoPlaybackPlatform, VideoMediaInput, VideoPlayerPresentation, VideoPlayerActions, VideoPlayerUiStateHolder) -> PlayerRenderPorts,
    val queue: kotlinx.coroutines.flow.StateFlow<com.aritxonly.bdfun.core.application.PlaybackQueueState>,
    val initialAudioOnly: () -> Boolean = { false },
)
