package com.aritxonly.bdfun.feature.video.presentation

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import com.aritxonly.bdfun.core.application.ForegroundMediaSession
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackVideoTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val DefaultZeroVideoFrameRate: StateFlow<Float> = MutableStateFlow(0f)

/** 一个播放器组合的原生接缝；展示不读取解码器、Media3 轨道或平台会话实现。 */
interface VideoPlaybackPlatform : PlaybackController {
    val userAgent: String

    val supportsDolbyAudio: Boolean
        get() = false

    val videoOutputTarget: StateFlow<PlaybackVideoTarget?>

    /** 当前选中视频轨的真实帧率（`Format.frameRate`）；未知时为 `0f`。 */
    val videoFrameRate: StateFlow<Float>
        get() = DefaultZeroVideoFrameRate

    fun createOutput(context: Context): VideoOutput
    /** 竖屏信息流专用输出：默认复用 [createOutput]；平台实现可对标准 SDR 启用纹理表面以避免 SurfaceView 穿透闪烁。 */
    fun createPortraitOutput(context: Context): VideoOutput = createOutput(context)
    fun setVideoEnabled(enabled: Boolean)
    fun setTunneledPlayback(enabled: Boolean) {}
    fun createMediaSession(
        context: Context, title: String, artist: String, artworkUrl: String?, shareUrl: String,
        onQueueSelected: (Int) -> Unit,
        onNext: (() -> Unit)? = null,
        onPrevious: (() -> Unit)? = null,
    ): ForegroundMediaSession
}

data class VideoOutputViewport(
    val width: Int,
    val height: Int,
    val hostWidth: Int,
    val hostHeight: Int,
)

interface VideoOutput {
    val view: View
    var resizeMode: Int
    var mirrored: Boolean

    /** 原生内容表面的可见尺寸，以及它所在的原生输出宿主尺寸。 */
    val viewport: StateFlow<VideoOutputViewport?>? get() = null

    /** 零拷贝 SurfaceView 下通过 PixelCopy 按需抓 1/3 缩略帧；受保护或未就绪表面安全返回 null。 */
    fun captureThirdSize(): Bitmap?

    /** 按指定最大宽度截取清晰视频帧（受保护 HDR/DV 表面返回 null）；需在后台线程调用。 */
    fun captureFrame(maxWidthPx: Int = 1280): Bitmap? = captureThirdSize()

    /** 视频 Surface 帧率投票端口（由统一显示协调器驱使 FIXED_SOURCE / 清除锁频）。 */
    val surfaceFrameRatePort: com.aritxonly.bdfun.core.application.VideoSurfaceFrameRatePort?
        get() = null

    /** 下发基于硬件合成层的视频 SurfaceView 模糊区域（API 37+ SurfaceView.setBlurRegions）。 */
    fun updateSurfaceBlurRegions(
        requests: List<com.aritxonly.bdfun.core.domain.WindowOverlayBlurRequest>,
    ) {}

    /** 返回视频 Surface 合成器级掉帧遥测（API 37.2+ SurfaceView.registerOnJankDataListener）；无数据时返回 null。 */
    fun surfaceJankSnapshot(): com.aritxonly.bdfun.core.domain.SurfaceJankSnapshot? = null

    /** 换输出表面前先解绑，避免旧视图把新表面清掉。 */
    fun release()
}
