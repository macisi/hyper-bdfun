package com.aritxonly.bdfun.ui

import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import java.lang.ref.WeakReference
import com.aritxonly.bdfun.core.domain.HDR_HEADROOM_SYSTEM_DEFAULT
import com.aritxonly.bdfun.core.domain.INTERACTION_LINGER_MS
import com.aritxonly.bdfun.core.domain.INTERACTION_REFRESH_HZ
import com.aritxonly.bdfun.core.domain.PlayerFrameRateDecision
import com.aritxonly.bdfun.core.domain.decideHdrWindow
import com.aritxonly.bdfun.core.domain.decidePlayerFrameRate
import com.aritxonly.bdfun.core.domain.sanitizeDesiredHdrHeadroom
import com.aritxonly.bdfun.feature.video.presentation.VideoOutput
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 播放器 LTPO 动态刷新率（ARR/VRR）：
 * - 半屏不锁帧率且清除视频 Surface 锁频，保证评论列表 120Hz 丝滑滚动；
 * - 全屏静止观看且未开高刷弹幕：视频 Surface 下发 `FIXED_SOURCE` + 无缝切帧，窗口平滑匹配真实视频帧率；
 * - 全屏触控/打开控件/拖动进度条：瞬间切回 120Hz 并保持 [INTERACTION_LINGER_MS]；
 * - 开启 120Hz 自适应高刷弹幕且面板支持时：全屏维持高刷，关闭时落档至视频真实帧率。
 */
@Composable
internal fun BindPlayerWindowRefreshRate(
    playback: VideoPlaybackPlatform,
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
    highRefreshDanmaku: Boolean = false,
    fallbackVideoFps: Float = 0f,
    enabled: Boolean = true,
) {
    val activity = LocalContext.current.findHostActivity() ?: return
    val window = activity.window
    val controller = remember(window) { PlayerWindowRefreshRateController(window) }
    val panelMaxHz = remember(window) { resolveDisplayMaxRefreshHz(window) }
    val isTablet = com.aritxonly.bdfun.core.domain.isTabletDevice(
        androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp,
    )
    val allowLtpoVrr = !isTablet
    DisposableEffect(controller) {
        controller.attach()
        onDispose {
            ui.playerViewRef.value?.updateSurfaceFrameRate(0f, false)
            controller.restore()
        }
    }
    LaunchedEffect(controller, playback, ui, fullscreen, highRefreshDanmaku, fallbackVideoFps, panelMaxHz, enabled, allowLtpoVrr) {
        if (!enabled || !allowLtpoVrr || !fullscreen) {
            ui.playerViewRef.value?.updateSurfaceFrameRate(0f, false)
            controller.restore()
            return@LaunchedEffect
        }
        controller.setPowerSavingsBalanced(true)
        observeFullscreenRefreshRate(
            controller = controller,
            playback = playback,
            ui = ui,
            highRefreshDanmaku = highRefreshDanmaku,
            fallbackVideoFps = fallbackVideoFps,
            panelMaxHz = panelMaxHz,
            enabled = enabled,
            allowLtpoVrr = allowLtpoVrr,
        )
    }
}

@Composable
internal fun BindLocalPlayerWindowRefreshRate(
    playing: Boolean,
    interacting: Boolean,
    videoFps: Float,
    enabled: Boolean,
) {
    val activity = LocalContext.current.findHostActivity() ?: return
    val window = activity.window
    val controller = remember(window) { PlayerWindowRefreshRateController(window) }
    val panelMaxHz = remember(window) { resolveDisplayMaxRefreshHz(window) }
    val isTablet = com.aritxonly.bdfun.core.domain.isTabletDevice(
        androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp,
    )
    DisposableEffect(controller) { controller.attach(); onDispose { controller.restore() } }
    LaunchedEffect(controller, playing, interacting, videoFps, enabled, isTablet, panelMaxHz) {
        if (!enabled || isTablet) {
            controller.restore()
            return@LaunchedEffect
        }
        val decision = decidePlayerFrameRate(
            playing = playing, interacting = interacting, fullscreen = true,
            videoFrameRate = videoFps, panelMaxRefreshHz = panelMaxHz, enabled = true, allowLtpoVrr = true,
        )
        controller.setPowerSavingsBalanced(true)
        controller.apply(decision.windowHz)
    }
}

private data class PlayerVrrInputs(
    val tick: Int,
    val controlsOpen: Boolean,
    val videoOutput: VideoOutput?,
    val playing: Boolean,
    val trackFps: Float,
)

private suspend fun observeFullscreenRefreshRate(
    controller: PlayerWindowRefreshRateController,
    playback: VideoPlaybackPlatform,
    ui: VideoPlayerUiStateHolder,
    highRefreshDanmaku: Boolean,
    fallbackVideoFps: Float,
    panelMaxHz: Float,
    enabled: Boolean,
    allowLtpoVrr: Boolean,
) {
    var lastTick = ui.interactionTick.intValue
    var until = 0L
    val uiFlow = snapshotFlow {
        Triple(ui.interactionTick.intValue, playerControlsOpen(ui), ui.playerViewRef.value)
    }
    val playingFlow = playback.state.map { it.playing }.distinctUntilChanged()
    combine(uiFlow, playingFlow, playback.videoFrameRate) { (tick, open, out), active, fps ->
        PlayerVrrInputs(tick, open, out, active, fps)
    }.collectLatest { input ->
        val now = SystemClock.uptimeMillis()
        if (input.tick != lastTick) {
            lastTick = input.tick
            until = now + INTERACTION_LINGER_MS
        }
        val effectiveFps = if (input.trackFps > 0f) input.trackFps else fallbackVideoFps
        val decision = decidePlayerFrameRate(
            playing = input.playing,
            interacting = input.controlsOpen || now < until,
            fullscreen = true,
            videoFrameRate = effectiveFps,
            highRefreshDanmaku = highRefreshDanmaku,
            panelMaxRefreshHz = panelMaxHz,
            enabled = enabled,
            allowLtpoVrr = allowLtpoVrr,
        )
        applyDecision(controller, input.videoOutput, decision)
        if (!input.controlsOpen && now < until) {
            delay(until - now)
            val settled = decidePlayerFrameRate(
                playing = input.playing,
                interacting = false,
                fullscreen = true,
                videoFrameRate = effectiveFps,
                highRefreshDanmaku = highRefreshDanmaku,
                panelMaxRefreshHz = panelMaxHz,
                enabled = enabled,
                allowLtpoVrr = allowLtpoVrr,
            )
            applyDecision(controller, input.videoOutput, settled)
        }
    }
}

private fun applyDecision(
    controller: PlayerWindowRefreshRateController,
    output: VideoOutput?,
    decision: PlayerFrameRateDecision,
) {
    output?.updateSurfaceFrameRate(decision.surfaceFrameRateHz, decision.fixedSourceSurface)
    controller.apply(decision.windowHz)
}

/**
 * 播放器窗口 HDR 色彩模式、10-bit 像素格式与系统默认 HDR Headroom 统一管理：
 * - HDR10 / HLG / 杜比视界开启 `COLOR_MODE_HDR` 与 `RGBA_1010102`，
 *   无论半屏还是全屏均显式保持 `desiredHdrHeadroom = 0f`，交由系统 HBM / DVS 按原生曲线激发峰值亮度；
 * - 切回普通 SDR 或离开播放器时完整还原窗口色彩模式、像素格式与 headroom。
 */
@Composable
internal fun BindPlayerWindowHdrHeadroom(
    outputMode: PlaybackVideoOutputMode,
    fullscreen: Boolean,
) {
    val activity = LocalContext.current.findHostActivity() ?: return
    val window = activity.window
    val controller = remember(window) { PlayerWindowHdrController(window) }
    DisposableEffect(controller) { onDispose(controller::restore) }
    LaunchedEffect(controller, outputMode, fullscreen) {
        val decision = decideHdrWindow(
            isHdr = outputMode == PlaybackVideoOutputMode.Hdr,
            isDolbyVision = outputMode == PlaybackVideoOutputMode.DolbyVision,
            fullscreen = fullscreen,
        )
        if (!decision.hdrColorMode) {
            controller.restore()
            return@LaunchedEffect
        }
        controller.enableHdr(decision.desiredHdrHeadroom)
    }
}

/** 控件、面板、拖动任一可见都算「正在操作」，此时提升窗口帧率以保证交互跟手。 */
internal fun playerControlsOpen(ui: VideoPlayerUiStateHolder): Boolean =
    ui.controlsVisible.value || ui.speedMenu.value || ui.qualityMenu.value ||
        ui.halfMoreOpen.value || ui.fsInputOpen.value || ui.fsScrubbing.value ||
        ui.fsPanel.value != FullscreenPanel.None

/**
 * 窗口刷新率下发器：API 35+ 走 LTPO 原生 `decorView.setRequestedFrameRate` 无缝 ARR，
 * 不写 `preferredRefreshRate` 避免旧式显示模式切换触发黑屏/微闪。
 */
internal class PlayerWindowRefreshRateController(private val window: Window) {
    var appliedHz: Float = Float.NaN
        private set
    private var powerSavingsBalancedActive = false

    fun attach() {
        WindowFrameRateApi35.configureTouchBoost(window)
    }

    fun setPowerSavingsBalanced(enabled: Boolean) {
        if (powerSavingsBalancedActive == enabled) return
        powerSavingsBalancedActive = enabled
        WindowFrameRateApi35.setPowerSavingsBalanced(window, enabled)
    }

    fun apply(hz: Float) {
        val normalized = if (hz.isFinite() && hz > 0f) hz else 0f
        if (normalized == appliedHz) return
        appliedHz = normalized
        runCatching { WindowFrameRateApi35.setRequestedFrameRate(window, normalized) }
    }

    fun restore() {
        setPowerSavingsBalanced(false)
        apply(0f)
    }
}

private class WindowHdrLease(
    val previousColorMode: Int,
    val ownedColorMode: Boolean,
    val previousFormat: Int,
    val ownedFormat: Boolean,
    val previousHeadroom: Float,
) {
    private val holders = mutableListOf<WeakReference<PlayerWindowHdrController>>()

    fun add(controller: PlayerWindowHdrController) {
        holders.removeAll { it.get() == null || it.get() === controller }
        holders += WeakReference(controller)
    }

    fun remove(controller: PlayerWindowHdrController) {
        holders.removeAll { it.get() == null || it.get() === controller }
    }

    fun pruneAndIsEmpty(): Boolean {
        holders.removeAll { it.get() == null }
        return holders.isEmpty()
    }
}

internal class PlayerWindowHdrController(private val window: Window) {
    private var headroomApplied = false
    private var hdrSessionActive = false
    var appliedHeadroom: Float = HDR_HEADROOM_SYSTEM_DEFAULT
        private set

    fun enableHdr(desiredHeadroom: Float = HDR_HEADROOM_SYSTEM_DEFAULT) {
        runCatching {
            val decor = window.decorView
            val existing = decor.getTag(R.id.tag_window_hdr_lease) as? WindowHdrLease
            val lease = existing ?: WindowHdrLease(
                previousColorMode = window.colorMode,
                ownedColorMode = window.colorMode != ActivityInfo.COLOR_MODE_HDR,
                previousFormat = window.attributes.format,
                ownedFormat = window.attributes.format != PixelFormat.RGBA_1010102,
                previousHeadroom = if (Build.VERSION.SDK_INT >= 35) WindowHdrApi35.getDesiredHdrHeadroom(window) else HDR_HEADROOM_SYSTEM_DEFAULT,
            ).also { decor.setTag(R.id.tag_window_hdr_lease, it) }
            if (window.colorMode != ActivityInfo.COLOR_MODE_HDR) window.colorMode = ActivityInfo.COLOR_MODE_HDR
            if (window.attributes.format != PixelFormat.RGBA_1010102) window.setFormat(PixelFormat.RGBA_1010102)
            lease.add(this)
            hdrSessionActive = true
        }
        applyHeadroom(desiredHeadroom)
    }

    fun applyHeadroom(desiredHeadroom: Float) {
        val safe = sanitizeDesiredHdrHeadroom(desiredHeadroom)
        if (headroomApplied && safe == appliedHeadroom) return
        appliedHeadroom = safe
        headroomApplied = true
        if (Build.VERSION.SDK_INT >= 35) WindowHdrApi35.setDesiredHdrHeadroom(window, safe)
    }

    fun restore() {
        if (!hdrSessionActive && !headroomApplied) return
        appliedHeadroom = HDR_HEADROOM_SYSTEM_DEFAULT
        headroomApplied = false
        hdrSessionActive = false
        val decor = window.decorView
        val lease = decor.getTag(R.id.tag_window_hdr_lease) as? WindowHdrLease ?: return
        lease.remove(this)
        if (!lease.pruneAndIsEmpty()) return
        decor.setTag(R.id.tag_window_hdr_lease, null)
        runCatching {
            if (Build.VERSION.SDK_INT >= 35) {
                WindowHdrApi35.setDesiredHdrHeadroom(window, sanitizeDesiredHdrHeadroom(lease.previousHeadroom))
            }
            if (lease.ownedFormat) window.setFormat(lease.previousFormat)
            if (lease.ownedColorMode) window.colorMode = lease.previousColorMode
        }
    }
}

private fun resolveDisplayMaxRefreshHz(window: Window): Float = runCatching {
    val display = window.decorView.display ?: window.context.display
    val maxSupported = display.supportedModes.maxOfOrNull { it.refreshRate } ?: display.refreshRate
    if (maxSupported.isFinite() && maxSupported > 0f) maxSupported else INTERACTION_REFRESH_HZ
}.getOrDefault(INTERACTION_REFRESH_HZ)

@RequiresApi(35)
private object WindowFrameRateApi35 {
    fun configureTouchBoost(window: Window) {
        runCatching { window.setFrameRateBoostOnTouchEnabled(true) }
    }

    fun setPowerSavingsBalanced(window: Window, enabled: Boolean) {
        runCatching { window.setFrameRatePowerSavingsBalanced(enabled) }
    }

    fun setRequestedFrameRate(window: Window, hz: Float) {
        val value = if (hz.isFinite() && hz > 0f) hz else View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
        window.decorView.setRequestedFrameRate(value)
        window.decorView.invalidate()
    }
}

@RequiresApi(35)
private object WindowHdrApi35 {
    fun getDesiredHdrHeadroom(window: Window): Float =
        runCatching { window.desiredHdrHeadroom }.getOrDefault(HDR_HEADROOM_SYSTEM_DEFAULT)

    fun setDesiredHdrHeadroom(window: Window, headroom: Float) {
        runCatching { window.setDesiredHdrHeadroom(headroom) }
    }
}
