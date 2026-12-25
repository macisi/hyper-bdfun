package com.aritxonly.bdfun.ui

import android.content.pm.ActivityInfo
import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.view.View
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.domain.HDR_HEADROOM_SYSTEM_DEFAULT
import com.aritxonly.bdfun.core.domain.INTERACTION_LINGER_MS
import com.aritxonly.bdfun.core.domain.INTERACTION_REFRESH_HZ
import com.aritxonly.bdfun.core.domain.PlayerFrameRateDecision
import com.aritxonly.bdfun.core.domain.decideHdrWindow
import com.aritxonly.bdfun.core.domain.decidePlayerFrameRate
import com.aritxonly.bdfun.core.domain.interpolateHdrHeadroom
import com.aritxonly.bdfun.core.domain.sanitizeDesiredHdrHeadroom
import com.aritxonly.bdfun.feature.video.presentation.VideoOutput
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.abs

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
) {
    val activity = LocalContext.current.findHostActivity() ?: return
    val window = activity.window
    val controller = remember(window) { PlayerWindowRefreshRateController(window) }
    val panelMaxHz = remember(window) { resolveDisplayMaxRefreshHz(window) }
    DisposableEffect(controller) {
        controller.attach()
        onDispose {
            ui.playerViewRef.value?.updateSurfaceFrameRate(0f, false)
            controller.restore()
        }
    }
    LaunchedEffect(controller, playback, ui, fullscreen, highRefreshDanmaku, fallbackVideoFps, panelMaxHz) {
        if (!fullscreen) {
            ui.playerViewRef.value?.updateSurfaceFrameRate(0f, false)
            controller.restore()
            return@LaunchedEffect
        }
        observeFullscreenRefreshRate(
            controller = controller,
            playback = playback,
            ui = ui,
            highRefreshDanmaku = highRefreshDanmaku,
            fallbackVideoFps = fallbackVideoFps,
            panelMaxHz = panelMaxHz,
        )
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
 * 播放器窗口 HDR 色彩模式与 HDR Headroom 动态控制：
 * - HDR10 / 杜比视界视频开启 `COLOR_MODE_HDR`，并按半屏/全屏/控件显隐平滑过渡 `desiredHdrHeadroom`；
 * - 抑制系统默认无限余量造成的进退全屏亮度跳变以及暗场白色弹幕/图标刺眼。
 */
@Composable
internal fun BindPlayerWindowHdrHeadroom(
    outputMode: PlaybackVideoOutputMode,
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
) {
    val activity = LocalContext.current.findHostActivity() ?: return
    val window = activity.window
    val videoOutput by ui.playerViewRef
    val controller = remember(window) { PlayerWindowHdrController(window) }
    val panelMaxHdrRatio = remember(window) { resolveDisplayMaxHdrSdrRatio(window) }
    DisposableEffect(controller) { onDispose(controller::restore) }
    LaunchedEffect(controller, outputMode, ui, fullscreen, panelMaxHdrRatio, videoOutput) {
        controller.attachVideoOutput(videoOutput)
        if (outputMode == PlaybackVideoOutputMode.Standard) {
            controller.restore()
            return@LaunchedEffect
        }
        snapshotFlow { playerControlsOpen(ui) }
            .distinctUntilChanged()
            .collectLatest { controlsOpen ->
                val decision = decideHdrWindow(
                    isHdr = outputMode == PlaybackVideoOutputMode.Hdr,
                    isDolbyVision = outputMode == PlaybackVideoOutputMode.DolbyVision,
                    fullscreen = fullscreen,
                    interacting = controlsOpen,
                    panelMaxHdrSdrRatio = panelMaxHdrRatio,
                )
                controller.enableHdrColorMode()
                val start = controller.appliedHeadroom
                val target = decision.desiredHdrHeadroom
                if (start > 0f && abs(target - start) > 0.08f) {
                    for (step in 1..4) {
                        controller.applyHeadroom(interpolateHdrHeadroom(start, target, step / 4f))
                        if (step < 4) delay(36L)
                    }
                } else {
                    controller.applyHeadroom(target)
                }
            }
    }
}

/** 控件、面板、拖动任一可见都算「正在操作」，此时提升窗口帧率并收窄 HDR UI 余量。 */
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

    fun attach() {
        if (Build.VERSION.SDK_INT >= 35) {
            WindowFrameRateApi35.configureWindowPolicies(window)
        }
    }

    fun apply(hz: Float) {
        val normalized = if (hz.isFinite() && hz > 0f) hz else 0f
        if (normalized == appliedHz) return
        appliedHz = normalized
        runCatching {
            if (Build.VERSION.SDK_INT >= 35) {
                WindowFrameRateApi35.setRequestedFrameRate(window, normalized)
            } else {
                window.attributes = window.attributes.apply { preferredRefreshRate = normalized }
            }
        }
    }

    fun restore() = apply(0f)
}

internal class PlayerWindowHdrController(private val window: Window) {
    private var ownedColorMode = false
    private var previousColorMode = ActivityInfo.COLOR_MODE_DEFAULT
    private var previousHeadroom = HDR_HEADROOM_SYSTEM_DEFAULT
    private var hdrSessionActive = false
    private var videoOutput: VideoOutput? = null
    var appliedHeadroom: Float = HDR_HEADROOM_SYSTEM_DEFAULT
        private set

    fun attachVideoOutput(output: VideoOutput?) {
        if (videoOutput === output) return
        videoOutput?.updateSurfaceHdrHeadroom(HDR_HEADROOM_SYSTEM_DEFAULT)
        videoOutput = output
        if (hdrSessionActive) {
            output?.updateSurfaceHdrHeadroom(appliedHeadroom)
        }
    }

    fun enableHdrColorMode() {
        runCatching {
            if (!hdrSessionActive) {
                hdrSessionActive = true
                if (Build.VERSION.SDK_INT >= 35) {
                    previousHeadroom = WindowHdrApi35.getDesiredHdrHeadroom(window)
                }
            }
            if (window.colorMode != ActivityInfo.COLOR_MODE_HDR) {
                previousColorMode = window.colorMode
                ownedColorMode = true
                window.colorMode = ActivityInfo.COLOR_MODE_HDR
            }
        }
    }

    fun applyHeadroom(desiredHeadroom: Float) {
        val safe = sanitizeDesiredHdrHeadroom(desiredHeadroom)
        if (safe == appliedHeadroom) return
        appliedHeadroom = safe
        if (Build.VERSION.SDK_INT >= 35) {
            WindowHdrApi35.setDesiredHdrHeadroom(window, safe)
        }
        videoOutput?.updateSurfaceHdrHeadroom(safe)
    }

    fun restore() {
        if (!hdrSessionActive && appliedHeadroom == HDR_HEADROOM_SYSTEM_DEFAULT && !ownedColorMode) return
        appliedHeadroom = HDR_HEADROOM_SYSTEM_DEFAULT
        runCatching {
            if (Build.VERSION.SDK_INT >= 35) {
                WindowHdrApi35.setDesiredHdrHeadroom(window, sanitizeDesiredHdrHeadroom(previousHeadroom))
            }
            if (ownedColorMode) {
                window.colorMode = previousColorMode
            }
        }
        videoOutput?.updateSurfaceHdrHeadroom(HDR_HEADROOM_SYSTEM_DEFAULT)
        ownedColorMode = false
        hdrSessionActive = false
        previousHeadroom = HDR_HEADROOM_SYSTEM_DEFAULT
    }
}

private fun resolveDisplayMaxRefreshHz(window: Window): Float = runCatching {
    val display = window.decorView.display ?: window.context.display
    val maxSupported = display.supportedModes.maxOfOrNull { it.refreshRate } ?: display.refreshRate
    if (maxSupported.isFinite() && maxSupported > 0f) maxSupported else INTERACTION_REFRESH_HZ
}.getOrDefault(INTERACTION_REFRESH_HZ)

private fun resolveDisplayMaxHdrSdrRatio(window: Window): Float = runCatching {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return 0f
    val display = window.decorView.display ?: window.context.display
    DisplayHdrApi34.maxHdrSdrRatio(display)
}.getOrDefault(0f)

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private object DisplayHdrApi34 {
    fun maxHdrSdrRatio(display: Display): Float =
        if (display.isHdrSdrRatioAvailable) display.highestHdrSdrRatio else 0f
}

@RequiresApi(35)
private object WindowFrameRateApi35 {
    fun configureWindowPolicies(window: Window) {
        runCatching {
            window.setFrameRateBoostOnTouchEnabled(true)
            window.setFrameRatePowerSavingsBalanced(true)
        }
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
