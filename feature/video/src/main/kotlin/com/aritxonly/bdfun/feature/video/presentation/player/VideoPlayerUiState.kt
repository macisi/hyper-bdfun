package com.aritxonly.bdfun.ui

import android.content.pm.ActivityInfo
import com.aritxonly.bdfun.core.application.ForegroundMediaSession
import com.aritxonly.bdfun.core.application.PlaybackAudioTrackInfo
import com.aritxonly.bdfun.feature.video.presentation.VideoOutput
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Job

/** 原 remember(Unit) 的瞬时 UI/资源引用；状态对象与播放器组合同生命周期。 */
class VideoPlayerUiStateHolder(
    initialSpeed: Float, initialAutoPlayNext: Boolean, initialLoopMode: Int, initialFullscreen: Boolean,
    val halfMoreOpen: MutableState<Boolean>,
    initialAudioOnly: Boolean = false,
    val statsBridge: VideoPlayerStatsBridge = VideoPlayerStatsBridge(),
    initialAudioPreference: com.aritxonly.bdfun.core.domain.PlaybackAudioPreference =
        com.aritxonly.bdfun.core.domain.PlaybackAudioPreference.Auto,
) {
    val danmakuHit = PlayerDanmakuHit()

    val showBuffering = mutableStateOf(false)
    val usingFallback = mutableStateOf(false)
    var compatibilityUrl: String? = null
    var requestCompatibility: (() -> Unit)? = null
    val usingOriginal = mutableStateOf(false)
    val lastProgressSaveAt = mutableLongStateOf(0L)
    val controlsVisible = mutableStateOf(false)
    internal var recommendationDrawer by mutableStateOf(RecommendationDrawerMotion())
    val speed = mutableFloatStateOf(initialSpeed)
    val speedMenu = mutableStateOf(false)
    val qualityMenu = mutableStateOf(false)
    val fsPanel = mutableStateOf(FullscreenPanel.None)
    val fsPanelBackProgress = mutableFloatStateOf(0f)
    val fsPanelTransitionVisible = mutableStateOf(false)
    val fsInputOpen = mutableStateOf(false)
    val fsLocked = mutableStateOf(false)
    val fsLockHint = mutableStateOf(false)
    val fsAudioOnly = mutableStateOf(initialAudioOnly)
    val fsAudioSingleTrackPlay = mutableStateOf(false)
    val fsAudioAutoPlayOverride = mutableStateOf(false)
    val listenListSelection = mutableStateOf<com.aritxonly.bdfun.core.domain.ListenListSelection>(
        com.aritxonly.bdfun.core.domain.ListenListSelection.Auto,
    )
    val fsAutoPlayNext = mutableStateOf(initialAutoPlayNext)
    val fsLoopMode = mutableIntStateOf(initialLoopMode.coerceIn(0, 2))
    val fsMirror = mutableStateOf(false)
    val fsResizeMode = mutableIntStateOf(0)
    val fsColorAssist = mutableIntStateOf(0)
    val fsSubtitlesOn = mutableStateOf(true)
    val fsSleepAt = mutableLongStateOf(0L)
    val audioMuxedOnlyFallback = mutableStateOf(false)
    val audioQueueDrawerOpen = mutableStateOf(false)
    val audioSleepTimerOpen = mutableStateOf(false)
    val vinylMotion = AudioVinylMotionStateHolder()
    val fsSeekLook = mutableFloatStateOf(0f)
    val fsScrubbing = mutableStateOf(false)
    val fsBarPreviewMs = mutableLongStateOf(-1L)
    val boosting = mutableStateOf(false)
    val boostSpeed = mutableFloatStateOf(2.5f)
    val videoScale = mutableFloatStateOf(1f)
    val videoRotation = mutableFloatStateOf(0f)
    val videoOffset = mutableStateOf(Offset.Zero)
    val frameMs = mutableLongStateOf(0L)
    /** 常显进度条用的位置/总长：每秒采一次，只在绘制阶段读取，不触发播放器重组。 */
    val progressPositionMs = mutableLongStateOf(0L)
    val progressDurationMs = mutableLongStateOf(0L)
    val preparedMediaKey = mutableStateOf<String?>(null)
    internal val preparedAutoQuality = mutableStateOf(false)
    /** 上一次起播用的画面地址：退出听视频后靠它判断要不要按当前档位重新 prepare。 */
    val preparedVideoUrl = mutableStateOf<String?>(null)
    /** 上一次起播用的音轨地址：听视频里档位来回换不影响音轨，靠它判断能不能不重新起播。 */
    val preparedAudioUrl = mutableStateOf<String?>(null)
    val renderedMediaKey = mutableStateOf<String?>(null)
    internal val waitingForRelated = mutableStateOf<String?>(null)
    internal val previousRelatedFrame = mutableStateOf<String?>(null)
    val interactionTick = mutableIntStateOf(0)
    val volumeTip = mutableStateOf<Float?>(null)
    val brightnessTip = mutableStateOf<Float?>(null)
    val dragBase = mutableFloatStateOf(0.5f)
    val seekPreviewMs = mutableLongStateOf(-1L)
    val seekBaseMs = mutableLongStateOf(0L)
    val seekCancelArmed = mutableStateOf(false)
    val seekBarAnchorRatio = mutableFloatStateOf(-1f)
    val playerViewRef = mutableStateOf<VideoOutput?>(null)
    val mediaSession = mutableStateOf<ForegroundMediaSession?>(null)
    val lastFullscreenForControls = mutableStateOf(initialFullscreen)
    val hotDanmaku = mutableStateOf(com.aritxonly.bdfun.core.domain.HotDanmakuWindow())
    val inlineOrientation = mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
    val audioTrackInfo = mutableStateOf(PlaybackAudioTrackInfo())
    var defaultAudioPreference = initialAudioPreference
    val audioPreference = mutableStateOf(initialAudioPreference)
    var initialAudioFallbackActive: Boolean = false
    val audioSourceRevision = mutableIntStateOf(0)
    val rewindSubtitleWindow = mutableStateOf<com.aritxonly.bdfun.core.domain.RewindSubtitleWindow?>(null)
    val rewindSubtitleAutoSelected = mutableStateOf(false)

    fun currentListenPlayMode(): com.aritxonly.bdfun.core.domain.ListenPlayMode =
        com.aritxonly.bdfun.core.domain.resolveListenPlayMode(
            loopMode = fsLoopMode.intValue,
            autoPlayNext = fsAutoPlayNext.value || fsAudioAutoPlayOverride.value,
            singleTrackPlay = fsAudioSingleTrackPlay.value,
        )

    fun cycleListenPlayMode(): com.aritxonly.bdfun.core.domain.ListenPlayMode {
        val next = com.aritxonly.bdfun.core.domain.nextListenPlayMode(currentListenPlayMode())
        when (next) {
            com.aritxonly.bdfun.core.domain.ListenPlayMode.SinglePlay -> {
                fsAudioSingleTrackPlay.value = true
                fsAudioAutoPlayOverride.value = false
            }
            com.aritxonly.bdfun.core.domain.ListenPlayMode.Sequential -> {
                fsAudioSingleTrackPlay.value = false
                fsLoopMode.intValue = 0
                fsAudioAutoPlayOverride.value = true
            }
            com.aritxonly.bdfun.core.domain.ListenPlayMode.SingleLoop -> {
                fsAudioSingleTrackPlay.value = false
                fsLoopMode.intValue = 1
                fsAudioAutoPlayOverride.value = false
            }
            com.aritxonly.bdfun.core.domain.ListenPlayMode.ListLoop -> {
                fsAudioSingleTrackPlay.value = false
                fsLoopMode.intValue = 2
                fsAudioAutoPlayOverride.value = true
            }
        }
        return next
    }
}
