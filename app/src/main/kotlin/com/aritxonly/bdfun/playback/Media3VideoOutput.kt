@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.domain.HDR_HEADROOM_SYSTEM_DEFAULT
import com.aritxonly.bdfun.core.domain.SurfaceBlurRegionSpec
import com.aritxonly.bdfun.core.domain.SurfaceJankSnapshot
import com.aritxonly.bdfun.core.domain.SurfaceJankTracker
import com.aritxonly.bdfun.core.domain.WindowOverlayBlurRequest
import com.aritxonly.bdfun.core.domain.projectAllToSurfaceBlurRegions
import com.aritxonly.bdfun.core.domain.sanitizeDesiredHdrHeadroom
import com.aritxonly.bdfun.feature.video.presentation.VideoOutput
import com.aritxonly.bdfun.infra.playback.Media3PlaybackController
import com.aritxonly.bdfun.infra.playback.Media3VideoHandoffOutput
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal class Media3VideoOutput(
    context: Context,
    private val controller: Media3PlaybackController,
    /** 保留构造签名兼容；HyperOS 4 专版已全路径锁定硬件解码 + 零拷贝 SurfaceView。 */
    @Suppress("unused")
    private val decoderMode: Int = 0,
    private val surfaceFrameRateApplier: (Surface, Float, Boolean) -> Unit = ::applyVideoSurfaceFrameRate,
) : VideoOutput, Media3VideoHandoffOutput {
    override val view = FrameLayout(context)
    private var visible: PlayerView? = null
    private var visibleMode = PlaybackVideoOutputMode.Standard
    private var trackedHolder: SurfaceHolder? = null
    private var trackedSurfaceView: SurfaceView? = null
    private var requestedSurfaceHz = 0f
    private var requestedFixedSource = false
    private var appliedSurface: Surface? = null
    private var appliedHz = Float.NaN
    private var appliedFixed = false
    private var requestedBlurRequests: List<WindowOverlayBlurRequest> = emptyList()
    private var appliedBlurSpecs: List<SurfaceBlurRegionSpec> = emptyList()
    private var requestedHdrHeadroom: Float = HDR_HEADROOM_SYSTEM_DEFAULT
    private var appliedHdrHeadroom: Float = Float.NaN
    private val surfaceJankTracker = SurfaceJankTracker()
    private var detachSurfaceJankListener: (() -> Unit)? = null

    private val surfaceLayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        syncSurfaceBlurRegions()
    }

    private val holderCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            appliedSurface = null
            appliedHdrHeadroom = Float.NaN
            syncSurfaceFrameRate()
            syncSurfaceHdrHeadroom()
            syncSurfaceBlurRegions()
        }
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            syncSurfaceFrameRate()
            syncSurfaceHdrHeadroom()
            syncSurfaceBlurRegions()
        }
        override fun surfaceDestroyed(holder: SurfaceHolder) {
            appliedSurface = null
            appliedHz = Float.NaN
            appliedHdrHeadroom = Float.NaN
            appliedBlurSpecs = emptyList()
        }
    }

    override var resizeMode: Int = 0
        set(value) {
            field = value
            visible?.resizeMode = aspectMode()
        }

    init {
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

    override fun updateSurfaceFrameRate(frameRateHz: Float, fixedSource: Boolean) {
        val normalizedHz = if (frameRateHz.isFinite() && frameRateHz > 0f) frameRateHz else 0f
        val effectiveFixed = fixedSource && normalizedHz > 0f
        requestedSurfaceHz = normalizedHz
        requestedFixedSource = effectiveFixed
        syncSurfaceFrameRate()
    }

    override fun updateSurfaceBlurRegions(requests: List<WindowOverlayBlurRequest>) {
        if (requestedBlurRequests == requests) return
        requestedBlurRequests = requests
        syncSurfaceBlurRegions()
    }

    override fun updateSurfaceHdrHeadroom(desiredHeadroom: Float) {
        val safe = sanitizeDesiredHdrHeadroom(desiredHeadroom)
        if (requestedHdrHeadroom == safe) return
        requestedHdrHeadroom = safe
        syncSurfaceHdrHeadroom()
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

    override fun release() {
        requestedSurfaceHz = 0f
        requestedFixedSource = false
        requestedBlurRequests = emptyList()
        requestedHdrHeadroom = HDR_HEADROOM_SYSTEM_DEFAULT
        controller.detachVideoOutput(this)
        remove(visible)
        visible = null
    }

    private fun newSurfacePlayerView(player: Player, mode: PlaybackVideoOutputMode): PlayerView {
        // 全路径锁定零拷贝 SurfaceView：由 SurfaceFlinger 硬件合成器按原片 dataspace 直通转换色彩与 HDR。
        return (LayoutInflater.from(view.context)
            .inflate(R.layout.teak_player_view_surface, view, false) as PlayerView).apply {
            keepScreenOn = false
            setKeepContentOnPlayerReset(true)
            useController = false
            resizeMode = aspectMode()
            setShutterBackgroundColor(Color.BLACK)
            if (mode != PlaybackVideoOutputMode.DolbyVision) setBackgroundColor(Color.BLACK)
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
        syncSurfaceFrameRate()
        syncSurfaceHdrHeadroom()
        syncSurfaceBlurRegions()
    }

    private fun syncSurfaceFrameRate() {
        val surface = trackedHolder?.surface ?: return
        if (!surface.isValid) return
        if (appliedSurface === surface && appliedHz == requestedSurfaceHz && appliedFixed == requestedFixedSource) {
            return
        }
        appliedSurface = surface
        appliedHz = requestedSurfaceHz
        appliedFixed = requestedFixedSource
        surfaceFrameRateApplier(surface, requestedSurfaceHz, requestedFixedSource)
    }

    private fun syncSurfaceHdrHeadroom() {
        val surfaceView = trackedSurfaceView ?: return
        if (appliedHdrHeadroom == requestedHdrHeadroom) return
        appliedHdrHeadroom = requestedHdrHeadroom
        applyVideoSurfaceHdrHeadroom(surfaceView, requestedHdrHeadroom)
    }

    private fun syncSurfaceBlurRegions() {
        val surfaceView = trackedSurfaceView ?: return
        val specs = if (requestedBlurRequests.isEmpty()) {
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
        detachSurfaceJankListener?.invoke()
        detachSurfaceJankListener = null
        surfaceJankTracker.reset()
        trackedSurfaceView?.let { surfaceView ->
            surfaceView.removeOnLayoutChangeListener(surfaceLayoutListener)
            if (appliedBlurSpecs.isNotEmpty()) {
                applyVideoSurfaceBlurRegions(surfaceView, emptyList())
            }
            if (!appliedHdrHeadroom.isNaN() && appliedHdrHeadroom != HDR_HEADROOM_SYSTEM_DEFAULT) {
                applyVideoSurfaceHdrHeadroom(surfaceView, HDR_HEADROOM_SYSTEM_DEFAULT)
            }
        }
        trackedHolder?.let { holder ->
            holder.removeCallback(holderCallback)
            val surface = holder.surface
            if (surface != null && surface.isValid && appliedHz > 0f) {
                surfaceFrameRateApplier(surface, 0f, false)
            }
        }
        trackedSurfaceView = null
        trackedHolder = null
        appliedSurface = null
        appliedHz = Float.NaN
        appliedBlurSpecs = emptyList()
        appliedHdrHeadroom = Float.NaN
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

internal fun applyVideoSurfaceFrameRate(surface: Surface, frameRateHz: Float, fixedSource: Boolean) {
    if (!surface.isValid) return
    runCatching {
        if (frameRateHz > 0f && fixedSource) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SurfaceFrameRateApi31.setFixedSourceSeamless(surface, frameRateHz)
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            SurfaceFrameRateApi34.clear(surface)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SurfaceFrameRateApi31.clearFallback(surface)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private object SurfaceFrameRateApi31 {
    fun setFixedSourceSeamless(surface: Surface, frameRateHz: Float) {
        surface.setFrameRate(
            frameRateHz,
            Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
            Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS,
        )
    }

    fun clearFallback(surface: Surface) {
        surface.setFrameRate(
            0f,
            Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
            Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private object SurfaceFrameRateApi34 {
    fun clear(surface: Surface) {
        surface.clearFrameRate()
    }
}

private val pixelCopyHandler: Handler by lazy {
    HandlerThread("teak-surface-copy").apply { isDaemon = true; start() }.let { Handler(it.looper) }
}

private fun copySurfaceBitmap(surfaceView: SurfaceView, width: Int, height: Int): Bitmap? = runCatching {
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
    if (latch.await(45L, TimeUnit.MILLISECONDS) && status.get() == PixelCopy.SUCCESS) {
        bitmap
    } else {
        if (!finished.compareAndSet(false, true)) {
            bitmap.recycle()
        }
        null
    }
}.getOrNull()
