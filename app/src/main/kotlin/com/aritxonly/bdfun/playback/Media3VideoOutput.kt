@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.HandlerThread
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.domain.SurfaceBlurRegionSpec
import com.aritxonly.bdfun.core.domain.SurfaceJankSnapshot
import com.aritxonly.bdfun.core.domain.SurfaceJankTracker
import com.aritxonly.bdfun.core.domain.WindowOverlayBlurRequest
import com.aritxonly.bdfun.core.domain.projectAllToSurfaceBlurRegions
import com.aritxonly.bdfun.feature.video.presentation.VideoOutput
import com.aritxonly.bdfun.feature.video.presentation.VideoOutputViewport
import com.aritxonly.bdfun.infra.playback.Media3PlaybackController
import com.aritxonly.bdfun.infra.playback.Media3VideoHandoffOutput
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class Media3VideoOutput(
    context: Context,
    private val controller: Media3PlaybackController,
    /** 保留构造签名兼容；HyperOS 4 专版已全路径锁定硬件解码 + 零拷贝 SurfaceView。 */
    @Suppress("unused")
    private val decoderMode: Int = 0,
) : VideoOutput, Media3VideoHandoffOutput {
    override val view = FrameLayout(context)
    private val viewportState = MutableStateFlow<VideoOutputViewport?>(null)
    override val viewport = viewportState.asStateFlow()
    private val frameRateAdapter = com.aritxonly.bdfun.ui.AndroidSurfaceViewFrameRateAdapter()
    override val surfaceFrameRatePort: com.aritxonly.bdfun.core.application.VideoSurfaceFrameRatePort = frameRateAdapter
    private var visible: PlayerView? = null
    private var visibleMode = PlaybackVideoOutputMode.Standard
    private var trackedHolder: SurfaceHolder? = null
    private var trackedSurfaceView: SurfaceView? = null
    private var requestedBlurRequests: List<WindowOverlayBlurRequest> = emptyList()
    private var appliedBlurSpecs: List<SurfaceBlurRegionSpec> = emptyList()
    private val surfaceJankTracker = SurfaceJankTracker()
    private var detachSurfaceJankListener: (() -> Unit)? = null

    private val surfaceLayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        syncSurfaceBlurRegions()
        syncViewport()
    }

    private val hostLayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        syncViewport()
    }

    private val holderCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            syncSurfaceBlurRegions()
            syncViewport()
        }
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            syncSurfaceBlurRegions()
            syncViewport()
        }
        override fun surfaceDestroyed(holder: SurfaceHolder) {
            viewportState.value = null
            appliedBlurSpecs = emptyList()
        }
    }

    override var mirrored: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            val current = visible ?: return
            val player = current.player ?: return
            if (visibleMode != PlaybackVideoOutputMode.Standard) return
            // SurfaceView 的视频由系统单独合成。仅在标准 SDR 镜像期间使用可变换的纹理，
            // 保护 HDR / 杜比视界的 HWC 直通；关闭镜像后恢复零拷贝 SurfaceView。
            remove(current)
            visible = newSurfacePlayerView(player, visibleMode).also {
                view.addView(it, size())
                bindSurfaceHolder(it)
            }
        }

    override var resizeMode: Int = 0
        set(value) {
            field = value
            visible?.resizeMode = aspectMode()
        }

    init {
        view.addOnLayoutChangeListener(hostLayoutListener)
        controller.attachVideoOutput(this)
    }

    override fun show(player: Player, mode: PlaybackVideoOutputMode) {
        if (visible?.player === player && visibleMode == mode) return
        remove(visible)
        visibleMode = mode
        visible = newSurfacePlayerView(player, mode).also {
            view.addView(it, size())
            bindSurfaceHolder(it)
        }
    }

    override fun updateSurfaceBlurRegions(requests: List<WindowOverlayBlurRequest>) {
        if (requestedBlurRequests == requests) return
        requestedBlurRequests = requests
        syncSurfaceBlurRegions()
    }

    override fun surfaceJankSnapshot(): SurfaceJankSnapshot? =
        surfaceJankTracker.snapshot().takeIf { it.hasSamples }

    override fun captureThirdSize(): Bitmap? {
        if (visibleMode == PlaybackVideoOutputMode.DolbyVision) return null
        val surfaceView = visible?.videoSurfaceView as? SurfaceView ?: return null
        if (surfaceView.width <= 0 || surfaceView.height <= 0) return null
        if (!surfaceView.holder.surface.isValid) return null
        val width = (surfaceView.width / 3).coerceAtLeast(1)
        val height = (surfaceView.height / 3).coerceAtLeast(1)
        return copySurfaceBitmap(surfaceView, width, height)
    }

    override fun captureFrame(maxWidthPx: Int): Bitmap? {
        if (visibleMode != PlaybackVideoOutputMode.Standard) return null
        val surfaceView = visible?.videoSurfaceView as? SurfaceView ?: return null
        if (surfaceView.width <= 0 || surfaceView.height <= 0) return null
        if (!surfaceView.holder.surface.isValid) return null
        val targetW = surfaceView.width.coerceAtMost(maxWidthPx.coerceAtLeast(64))
        val targetH = (surfaceView.height.toLong() * targetW / surfaceView.width).toInt().coerceAtLeast(1)
        return copySurfaceBitmap(surfaceView, targetW, targetH, timeoutMs = 250L)
    }

    override fun release() {
        view.removeOnLayoutChangeListener(hostLayoutListener)
        frameRateAdapter.detach()
        requestedBlurRequests = emptyList()
        controller.detachVideoOutput(this)
        remove(visible)
        visible = null
    }

    private fun newSurfacePlayerView(player: Player, mode: PlaybackVideoOutputMode): PlayerView {
        // 正常及 HDR/杜比视界路径锁定零拷贝 SurfaceView：由 SurfaceFlinger 硬件合成器按原片 dataspace 直通转换色彩与 HDR；
        // 仅标准 SDR 镜像翻转期间临时使用纹理表面（TextureView）以支持 scaleX = -1f 水平镜像。
        val layout = if (mirrored && mode == PlaybackVideoOutputMode.Standard) {
            R.layout.teak_player_view
        } else {
            R.layout.teak_player_view_surface
        }
        return (LayoutInflater.from(view.context)
            .inflate(layout, view, false) as PlayerView).apply {
            keepScreenOn = false
            setKeepContentOnPlayerReset(true)
            useController = false
            resizeMode = aspectMode()
            setShutterBackgroundColor(Color.BLACK)
            if (mode != PlaybackVideoOutputMode.DolbyVision) setBackgroundColor(Color.BLACK)
            if (mirrored && videoSurfaceView is TextureView) videoSurfaceView?.scaleX = -1f
            this.player = player
        }
    }

    private fun bindSurfaceHolder(playerView: PlayerView) {
        val surfaceView = playerView.videoSurfaceView as? SurfaceView ?: return
        trackedSurfaceView = surfaceView
        trackedHolder = surfaceView.holder
        surfaceView.addOnLayoutChangeListener(surfaceLayoutListener)
        surfaceView.holder.addCallback(holderCallback)
        surfaceJankTracker.reset()
        detachSurfaceJankListener = attachVideoSurfaceJankListener(surfaceView, surfaceJankTracker)
        frameRateAdapter.attach(surfaceView)
        syncSurfaceBlurRegions()
    }

    private fun syncViewport() {
        val surface = trackedSurfaceView ?: return
        if (!surface.holder.surface.isValid || !surface.isAttachedToWindow) return
        val hostWidth = view.width
        val hostHeight = view.height
        // 等比内容已经由 PlayerView 测量。裁剪模式下只计算宿主内可见的部分。
        val width = minOf(surface.width, hostWidth)
        val height = minOf(surface.height, hostHeight)
        viewportState.value = if (width > 0 && height > 0) {
            VideoOutputViewport(width, height, hostWidth, hostHeight)
        } else {
            null
        }
    }

    private fun syncSurfaceBlurRegions() {
        val surfaceView = trackedSurfaceView ?: return
        // HDR10 / HLG / 杜比视界均需保持纯净 HWC 直通表面，避免附着 SurfaceControl 模糊区域触发 GPU 合成破坏 HDR 激发。
        val specs = if (visibleMode != PlaybackVideoOutputMode.Standard || requestedBlurRequests.isEmpty()) {
            emptyList()
        } else {
            val bounds = readViewWindowBounds(surfaceView) ?: return
            projectAllToSurfaceBlurRegions(requestedBlurRequests, bounds)
        }
        if (specs == appliedBlurSpecs) return
        appliedBlurSpecs = specs
        applyVideoSurfaceBlurRegions(surfaceView, specs)
    }

    private fun remove(playerView: PlayerView?) {
        if (playerView == null) return
        viewportState.value = null
        detachSurfaceJankListener?.invoke()
        detachSurfaceJankListener = null
        surfaceJankTracker.reset()
        trackedSurfaceView?.let { surfaceView ->
            surfaceView.removeOnLayoutChangeListener(surfaceLayoutListener)
            if (appliedBlurSpecs.isNotEmpty()) {
                applyVideoSurfaceBlurRegions(surfaceView, emptyList())
            }
        }
        trackedHolder?.removeCallback(holderCallback)
        frameRateAdapter.detach()
        trackedSurfaceView = null
        trackedHolder = null
        appliedBlurSpecs = emptyList()
        playerView.player = null
        view.removeView(playerView)
    }

    private fun size() = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
    )

    private fun aspectMode() = when (resizeMode) {
        1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
}

private val pixelCopyHandler: Handler by lazy {
    HandlerThread("teak-surface-copy").apply { isDaemon = true; start() }.let { Handler(it.looper) }
}

private fun copySurfaceBitmap(
    surfaceView: SurfaceView,
    width: Int,
    height: Int,
    timeoutMs: Long = 45L,
): Bitmap? = runCatching {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val status = AtomicInteger(PixelCopy.ERROR_UNKNOWN)
    val finished = AtomicBoolean(false)
    val latch = CountDownLatch(1)
    PixelCopy.request(
        surfaceView,
        bitmap,
        { code ->
            status.set(code)
            latch.countDown()
            if (!finished.compareAndSet(false, true)) {
                bitmap.recycle()
            }
        },
        pixelCopyHandler,
    )
    if (latch.await(timeoutMs, TimeUnit.MILLISECONDS) && status.get() == PixelCopy.SUCCESS) {
        bitmap
    } else {
        if (!finished.compareAndSet(false, true)) {
            bitmap.recycle()
        }
        null
    }
}.getOrNull()
