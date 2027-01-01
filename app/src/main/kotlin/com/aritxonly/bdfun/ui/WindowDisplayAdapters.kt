package com.aritxonly.bdfun.ui

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.Window
import androidx.compose.runtime.staticCompositionLocalOf
import com.aritxonly.bdfun.BdFunActivity
import com.aritxonly.bdfun.core.application.DisplayEnvironment
import com.aritxonly.bdfun.core.application.DisplaySchedulerPort
import com.aritxonly.bdfun.core.application.SurfaceFrameRateSpec
import com.aritxonly.bdfun.core.application.VideoSurfaceFrameRatePort
import com.aritxonly.bdfun.core.application.WindowDisplayCoordinator
import com.aritxonly.bdfun.core.application.WindowDisplayPort
import com.aritxonly.bdfun.core.application.WindowHdrSpec
import com.aritxonly.bdfun.core.application.WindowVrrSpec
import com.aritxonly.bdfun.core.domain.HDR_HEADROOM_SYSTEM_DEFAULT
import com.aritxonly.bdfun.core.domain.INTERACTION_REFRESH_HZ
import com.aritxonly.bdfun.core.domain.sanitizeDesiredHdrHeadroom
import kotlin.math.abs
import kotlin.math.roundToInt

/** 将期望帧率映射到当前屏幕支持的窗口 `preferredRefreshRate`（0f 表示交还系统默认调度）。 */
internal fun resolvePreferredWindowRefreshRateHz(requestedHz: Float, supportedRates: FloatArray): Float {
    if (!requestedHz.isFinite() || requestedHz <= 0f) return 0f
    val validRates = supportedRates.filter { it.isFinite() && it > 0f }.sorted()
    if (validRates.isEmpty()) return requestedHz
    val exactMatch = validRates
        .filter { abs(it - requestedHz) <= 1f }
        .minByOrNull { abs(it - requestedHz) }
    if (exactMatch != null) return exactMatch
    val lowPowerMultiple = validRates.firstOrNull { rate ->
        if (rate < requestedHz || rate > 60.5f) return@firstOrNull false
        val factor = (rate / requestedHz).roundToInt()
        factor >= 2 && abs(rate - requestedHz * factor) <= 1f
    }
    if (lowPowerMultiple != null) return lowPowerMultiple
    return validRates.firstOrNull { it >= requestedHz - 0.5f } ?: validRates.last()
}

/** 提供当前宿主窗口唯一 [WindowDisplayCoordinator] 的 Compose 局部上下文。 */
internal val LocalWindowDisplayCoordinator = staticCompositionLocalOf<WindowDisplayCoordinator?> { null }

/** 全仓唯一的 Android Window VRR 与 HDR 硬件写入适配器。 */
internal class AndroidWindowDisplayAdapter(
    private val window: Window,
    private val isAliveCheck: () -> Boolean,
) : WindowDisplayPort {
    private data class HdrBaseline(
        val previousColorMode: Int,
        val ownedColorMode: Boolean,
        val previousFormat: Int,
        val ownedFormat: Boolean,
        val previousHeadroom: Float,
    )

    private var hdrBaseline: HdrBaseline? = null
    private var appliedPowerSavingsBalanced: Boolean? = null
    private var appliedDecorRequestedHz: Float? = null
    private var appliedPreferredRefreshRate: Float? = null

    override val isAlive: Boolean
        get() = isAliveCheck()

    override fun configureTouchBoost() {
        runCatching { window.setFrameRateBoostOnTouchEnabled(true) }
    }

    override fun readPanelMaxRefreshHz(): Float = runCatching {
        val display = window.decorView.display ?: window.context.display
        val maxSupported = display.supportedModes.maxOfOrNull { it.refreshRate } ?: display.refreshRate
        if (maxSupported.isFinite() && maxSupported > 0f) maxSupported else INTERACTION_REFRESH_HZ
    }.getOrDefault(INTERACTION_REFRESH_HZ)

    override fun resetVrrCache() {
        appliedPowerSavingsBalanced = null
        appliedDecorRequestedHz = null
        appliedPreferredRefreshRate = null
    }

    override fun applyVrr(spec: WindowVrrSpec) {
        if (appliedPowerSavingsBalanced != spec.powerSavingsBalanced) {
            appliedPowerSavingsBalanced = spec.powerSavingsBalanced
            runCatching { window.setFrameRatePowerSavingsBalanced(spec.powerSavingsBalanced) }
        }
        val value = if (spec.windowHz.isFinite() && spec.windowHz > 0f) {
            spec.windowHz
        } else {
            View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
        }
        if (appliedDecorRequestedHz != value) {
            appliedDecorRequestedHz = value
            runCatching {
                window.decorView.setRequestedFrameRate(value)
                window.decorView.invalidate()
            }
        }
        val currentAttrsHz = runCatching { window.attributes.preferredRefreshRate }.getOrDefault(0f)
        val targetPreferredHz: Float? = when {
            spec.powerSavingsBalanced && spec.windowHz.isFinite() && spec.windowHz > 0f -> {
                val modes = runCatching {
                    (window.decorView.display ?: window.context.display)?.supportedModes
                }.getOrNull()
                val rates = modes?.map { it.refreshRate }?.toFloatArray() ?: FloatArray(0)
                resolvePreferredWindowRefreshRateHz(spec.windowHz, rates)
            }
            (appliedPreferredRefreshRate != null && appliedPreferredRefreshRate != 0f) || currentAttrsHz != 0f -> 0f
            else -> null
        }
        if (targetPreferredHz != null && appliedPreferredRefreshRate != targetPreferredHz) {
            appliedPreferredRefreshRate = targetPreferredHz
            runCatching {
                val attrs = window.attributes
                if (attrs.preferredRefreshRate != targetPreferredHz) {
                    attrs.preferredRefreshRate = targetPreferredHz
                    window.attributes = attrs
                }
            }
        }
    }

    override fun applyHdr(spec: WindowHdrSpec) {
        if (spec.hdrEnabled) {
            runCatching {
                if (hdrBaseline == null) {
                    hdrBaseline = HdrBaseline(
                        previousColorMode = window.colorMode,
                        ownedColorMode = window.colorMode != ActivityInfo.COLOR_MODE_HDR,
                        previousFormat = window.attributes.format,
                        ownedFormat = window.attributes.format != PixelFormat.RGBA_1010102,
                        previousHeadroom = runCatching { window.desiredHdrHeadroom }
                            .getOrDefault(HDR_HEADROOM_SYSTEM_DEFAULT),
                    )
                }
                if (window.colorMode != ActivityInfo.COLOR_MODE_HDR) window.colorMode = ActivityInfo.COLOR_MODE_HDR
                if (window.attributes.format != PixelFormat.RGBA_1010102) window.setFormat(PixelFormat.RGBA_1010102)
            }
            runCatching { window.setDesiredHdrHeadroom(sanitizeDesiredHdrHeadroom(spec.desiredHeadroom)) }
            return
        }
        val baseline = hdrBaseline ?: return
        hdrBaseline = null
        runCatching { window.setDesiredHdrHeadroom(sanitizeDesiredHdrHeadroom(baseline.previousHeadroom)) }
        runCatching {
            if (baseline.ownedFormat) window.setFormat(baseline.previousFormat)
            if (baseline.ownedColorMode) window.colorMode = baseline.previousColorMode
        }
    }

    fun readEnvironment(
        config: Configuration = window.context.resources.configuration,
        inPip: Boolean = false,
    ): DisplayEnvironment = DisplayEnvironment(
        smallestWidthDp = config.smallestScreenWidthDp,
        panelMaxRefreshHz = readPanelMaxRefreshHz(),
        inPip = inPip,
    )
}

/** 基于主线程 Handler 的单槽位一次性到期调度器。 */
internal class MainHandlerDisplayScheduler(
    private val handler: Handler = Handler(Looper.getMainLooper()),
) : DisplaySchedulerPort {
    private var pending: Runnable? = null

    override fun schedule(delayMs: Long, task: () -> Unit) {
        cancel()
        val runnable = Runnable {
            pending = null
            task()
        }
        pending = runnable
        handler.postDelayed(runnable, delayMs.coerceAtLeast(1L))
    }

    override fun cancel() {
        pending?.let(handler::removeCallbacks)
        pending = null
    }
}

/** 全仓唯一的视频 Surface 帧率适配器，由在线播放器与本地播放器共享。 */
internal class AndroidSurfaceViewFrameRateAdapter : VideoSurfaceFrameRatePort {
    private var trackedView: SurfaceView? = null
    private var trackedHolder: SurfaceHolder? = null
    private var latestSpec: SurfaceFrameRateSpec = SurfaceFrameRateSpec.Clear
    private var appliedSurface: Surface? = null
    private var appliedSpec: SurfaceFrameRateSpec? = null

    private val holderCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            appliedSurface = null
            sync(holder.surface)
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            sync(holder.surface)
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            appliedSurface = null
            appliedSpec = null
        }
    }

    fun attach(surfaceView: SurfaceView?) {
        if (trackedView === surfaceView) {
            sync(trackedHolder?.surface)
            return
        }
        detachTracked(clearLatest = false)
        val view = surfaceView ?: return
        trackedView = view
        trackedHolder = view.holder
        view.holder.addCallback(holderCallback)
        sync(view.holder.surface)
    }

    fun detach() = detachTracked(clearLatest = true)

    override fun applySurfaceFrameRate(spec: SurfaceFrameRateSpec) {
        latestSpec = spec
        sync(trackedHolder?.surface)
    }

    private fun detachTracked(clearLatest: Boolean) {
        trackedHolder?.let { holder ->
            holder.removeCallback(holderCallback)
            val surface = holder.surface
            if (surface != null && surface.isValid && (appliedSpec?.frameRateHz ?: 0f) > 0f) {
                runCatching { surface.clearFrameRate() }
            }
        }
        trackedView = null
        trackedHolder = null
        appliedSurface = null
        appliedSpec = null
        if (clearLatest) latestSpec = SurfaceFrameRateSpec.Clear
    }

    private fun sync(surface: Surface?) {
        if (surface == null || !surface.isValid) return
        if (appliedSurface === surface && appliedSpec == latestSpec) return
        appliedSurface = surface
        appliedSpec = latestSpec
        runCatching {
            if (latestSpec.fixedSource && latestSpec.frameRateHz > 0f) {
                surface.setFrameRate(
                    latestSpec.frameRateHz,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS,
                )
            } else {
                surface.clearFrameRate()
            }
        }
    }
}

internal fun BdFunActivity.createWindowDisplayCoordinator(
    adapter: AndroidWindowDisplayAdapter,
): WindowDisplayCoordinator = WindowDisplayCoordinator(
    initialEnvironment = adapter.readEnvironment(inPip = isInPictureInPictureMode),
    window = adapter,
    scheduler = MainHandlerDisplayScheduler(),
    clock = SystemClock::uptimeMillis,
)
