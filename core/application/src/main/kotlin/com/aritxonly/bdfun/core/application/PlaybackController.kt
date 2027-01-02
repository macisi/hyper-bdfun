package com.aritxonly.bdfun.core.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val EmptyAudioTrackInfo = MutableStateFlow(PlaybackAudioTrackInfo())
private val EmptyPlaybackTelemetry = MutableStateFlow(PlaybackTelemetry())
private val EmptyAudioFallback = MutableStateFlow(false)

enum class PlaybackPhase { Idle, Buffering, Ready, Ended }
data class PlaybackFailure(val code: String, val message: String?)
enum class PlaybackVideoOutputMode { Standard, Hdr, DolbyVision }

data class PlaybackVideoTarget(
    val qualityId: Int,
    val mode: PlaybackVideoOutputMode,
)

fun resolvePlaybackVideoTarget(quality: com.aritxonly.bdfun.core.model.video.Quality): PlaybackVideoTarget =
    PlaybackVideoTarget(
        qualityId = quality.id,
        mode = when {
            com.aritxonly.bdfun.core.domain.isDolbyVisionQuality(quality) -> PlaybackVideoOutputMode.DolbyVision
            quality.id == 125 || quality.codec.contains("hdr", ignoreCase = true) ||
                quality.codec.contains("dovi", ignoreCase = true) -> PlaybackVideoOutputMode.Hdr
            else -> PlaybackVideoOutputMode.Standard
        },
    )

/** 播放器当前真正选中的视频轨，来自 Media3 的 Format，不是设置里的期望档位。 */
data class PlaybackVideoTrack(
    val id: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val bitrate: Int = 0,
    val codecs: String? = null,
)

/** 解码后的画面尺寸与实际视频轨；轨信息用于显示自动档真正选中的清晰度。 */
data class PlaybackVideoFrame(
    val width: Int = 0,
    val height: Int = 0,
    val track: PlaybackVideoTrack? = null,
)

data class PlaybackSnapshot(
    val playing: Boolean = false, val playWhenReady: Boolean = false,
    val phase: PlaybackPhase = PlaybackPhase.Idle, val ready: Boolean = false, val ended: Boolean = false,
    val positionMs: Long = 0, val bufferedMs: Long = 0, val durationMs: Long = 0,
    val speed: Float = 1f, val error: PlaybackFailure? = null,
    /** 默认值表示画面尚未就绪。 */
    val videoFrame: PlaybackVideoFrame = PlaybackVideoFrame(),
) {
    /** 0 表示尚未就绪，用于把覆盖层限制在真实画面内。 */
    val videoWidth: Int get() = videoFrame.width
    val videoHeight: Int get() = videoFrame.height
    val videoTrack: PlaybackVideoTrack? get() = videoFrame.track
}
/** 自动恢复才检查此条件，用户手动点播放仍允许从头重播。 */
fun PlaybackSnapshot.canResumeAfterInterruption(): Boolean =
    !ended && !playWhenReady && (phase == PlaybackPhase.Ready || phase == PlaybackPhase.Buffering)

/** 退出视频页交给后台唱片时保留的已准备媒体源快照，供点唱片重进时无损回收避免重复起播。 */
data class HandedOffPlaybackState(
    val bvid: String,
    val mediaKey: String? = null,
    val videoUrl: String? = null,
    val audioUrl: String? = null,
    val audioPreference: com.aritxonly.bdfun.core.domain.PlaybackAudioPreference =
        com.aritxonly.bdfun.core.domain.PlaybackAudioPreference.Auto,
    val audioFallbackActive: Boolean = false,
)

/** 从后台唱片无损回收的存活播放器及其交接前媒体源快照。 */
data class ReclaimedPlayback(
    val controller: PlaybackController,
    val state: HandedOffPlaybackState,
)

/** 后台唱片切歌后生成新曲目的媒体源快照：切换为纯音频源并重置降级标记。 */
fun nextHandedOffStateForSkippedTrack(
    previous: HandedOffPlaybackState?,
    bvid: String,
    cid: Long,
    audioUrl: String,
): HandedOffPlaybackState = HandedOffPlaybackState(
    bvid = bvid,
    mediaKey = "$bvid:$cid",
    videoUrl = null,
    audioUrl = audioUrl,
    audioPreference = previous?.audioPreference ?: com.aritxonly.bdfun.core.domain.PlaybackAudioPreference.Auto,
    audioFallbackActive = false,
)
data class PlaybackSource(
    val videoUrl: String, val audioUrl: String? = null,
    val headers: Map<String, String> = emptyMap(), val userAgent: String,
    val resumePositionMs: Long = 0, val autoPlay: Boolean = true, val speed: Float = 1f,
    val mediaKey: String? = null,
    /** 投屏优先用能带声音的渐进流（durl）；没有时才退回 [videoUrl]。 */
    val castUrl: String? = null,
    /** 非 null 时用本地 MPD 播放：换档只改轨道选择，不重建播放源，音频不会断。 */
    val dash: PlaybackDashSource? = null,
    val videoTarget: PlaybackVideoTarget? = null,
    val audioOnly: Boolean = false,
)

data class RefreshedPlaybackSource(
    val source: PlaybackSource,
    val onCommitted: () -> Unit = {},
)

fun interface PlaybackSourceRefresher {
    suspend fun refresh(): RefreshedPlaybackSource?
}

fun PlaybackSource.isExpiredAt(nowEpochSec: Long): Boolean =
    com.aritxonly.bdfun.core.domain.isAnyPlaybackUrlExpired(
        listOf(videoUrl, audioUrl, dash?.manifest),
        nowEpochSec = nowEpochSec,
    )

/** 前台、后台和系统媒体控件共享传输控制，不暴露 Media3 或 Android 类型。 */
interface PlaybackController {
    val state: StateFlow<PlaybackSnapshot>
    val audioTrackInfo: StateFlow<PlaybackAudioTrackInfo> get() = EmptyAudioTrackInfo
    val telemetry: StateFlow<PlaybackTelemetry> get() = EmptyPlaybackTelemetry
    /** 当前会话是否已从无损/杜比音轨自动降级为标准 AAC。 */
    val audioFallbackActive: StateFlow<Boolean> get() = EmptyAudioFallback
    fun sampleTelemetry(): PlaybackTelemetry = telemetry.value
    fun refresh(): PlaybackSnapshot
    /**
     * 只读当前播放位置：不读设置、不加锁、不发布状态。
     * 给弹幕时钟、常显进度条这类高频读取用，避免每秒几十次惊动整棵界面。
     */
    fun currentPositionMs(): Long = state.value.positionMs
    fun prepare(source: PlaybackSource)
    fun prepare(source: PlaybackSource, refresher: PlaybackSourceRefresher?) {
        prepare(source)
    }
    /** 复用已预热播放源时就地绑定最新续期回调，不重建底层媒体源。 */
    fun updateSourceRefresher(refresher: PlaybackSourceRefresher?) {}
    /**
     * 只换视频档位：当前已经是同一内容的 DASH 自适应源时，直接改轨道选择。
     *
     * @return true 表示已经在原位切换（播放位置/音频轨都没动）；false 表示调用方要按原方式重建播放源。
     */
    fun selectVideoQuality(qualityId: Int): Boolean = false
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    /**
     * 跳到指定位置并起播：评论时间点、弹幕跳转用。
     *
     * 只 [seekTo] 在暂停时只会挪进度条；而先 play 再 seek 又会被 Ended 的重播逻辑拉回 0，
     * 所以把「清结束标记 + seek + play」收成一个动作，具体实现可绕开自己的重播分支。
     */
    fun seekToAndPlay(positionMs: Long) {
        acknowledgeEnd()
        seekTo(positionMs)
        play()
    }
    /** 通知播放层当前是自动画质还是显式档位，无需重建媒体源。 */
    fun setAutomaticVideoQuality(enabled: Boolean) {}
    /** 已稳定的实际画面像素尺寸；0 表示当前没有可见的视频输出。 */
    fun setVideoViewport(widthPx: Int, heightPx: Int) {}
    fun setSpeed(speed: Float)
    /** 动态调节播放器输出音量（0f..1f），供进程级定时关闭渐弱动画使用。 */
    fun setVolume(volume: Float) {}
    /** 拖动或连续快进期间切换为关键帧快切（`CLOSEST_SYNC`），松手恢复精确落点（`EXACT`）。 */
    fun setScrubbingMode(scrubbing: Boolean) {}
    /** 手动选择音轨偏好（DASH 源优先原位无缝切换，非 DASH 返回 `false` 由调用方重建源）。 */
    fun selectAudioPreference(preference: com.aritxonly.bdfun.core.domain.PlaybackAudioPreference): Boolean = false
    /** 通知播放器当前是否处于后台纯听模式，便于协同硬件音频直通（AudioOffload）策略。 */
    fun setBackgroundAudioOnly(enabled: Boolean) {}
    /** 正交更新用户纯听态与前后台/画中画状态，避免回前台时误关 AudioOffload 引发停顿。 */
    fun setAudioModeState(userAudioOnly: Boolean, appInBackground: Boolean, inPip: Boolean) {
        setBackgroundAudioOnly(appInBackground && !inPip)
    }
    fun acknowledgeEnd()
    fun release()
    fun addListener(listener: Listener)
    fun removeListener(listener: Listener)

    /** 当前视频直链；投屏需要把同一地址交给电视端。没有可投源时为 null。 */
    val currentMediaUrl: String? get() = null
    /** 当前播放器网络请求累计接收字节数。 */
    val transferredBytes: Long get() = 0L

    interface Listener {
        fun onRenderedFirstFrame() {}
        fun onPlayingChanged(playing: Boolean) {}
        fun onPhaseChanged(phase: PlaybackPhase) {}
        fun onError(error: PlaybackFailure) {}
    }
}
