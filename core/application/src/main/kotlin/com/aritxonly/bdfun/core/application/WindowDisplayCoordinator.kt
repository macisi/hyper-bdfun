package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.INLINE_INTERACTION_LINGER_MS
import com.aritxonly.bdfun.core.domain.INTERACTION_LINGER_MS
import com.aritxonly.bdfun.core.domain.INTERACTION_REFRESH_HZ
import com.aritxonly.bdfun.core.domain.decideHdrWindow
import com.aritxonly.bdfun.core.domain.decidePlayerFrameRate
import com.aritxonly.bdfun.core.domain.sanitizeDesiredHdrHeadroom
import com.aritxonly.bdfun.core.domain.targetPlaybackRefreshRate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val SCAFFOLD_IDLE_MS = 1_500L

/**
 * 单窗口显示仲裁协调器：统一收口同一 Window 下的页面空闲 VRR（`smartRefresh`）、
 * 播放器 VRR（窗口 + Surface）、交互驻留计时与重叠 HDR 租约引用计数。
 */
class WindowDisplayCoordinator(
    initialEnvironment: DisplayEnvironment,
    private val window: WindowDisplayPort,
    private val scheduler: DisplaySchedulerPort,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class ScaffoldEntry(var spec: ScaffoldDisplaySpec) {
        var closed: Boolean = false
    }

    private class PlaybackEntry(
        var spec: PlaybackDisplaySpec,
        var surface: VideoSurfaceFrameRatePort?,
    ) {
        var lingerUntilMs: Long = 0L
        var closed: Boolean = false
    }

    private val scaffoldLeases = mutableListOf<ScaffoldEntry>()
    private val playbackLeases = mutableListOf<PlaybackEntry>()

    private var env: DisplayEnvironment = sanitizeEnvironment(initialEnvironment)
    private var scaffoldLastTouchMs: Long = clock()
    private var touchBoostConfigured: Boolean = false
    private var destroyed: Boolean = false

    private var lastAppliedVrr: WindowVrrSpec? = null
    private var lastAppliedHdr: WindowHdrSpec? = null
    private var activeSurfacePort: VideoSurfaceFrameRatePort? = null
    private var lastAppliedSurfaceSpec: SurfaceFrameRateSpec = SurfaceFrameRateSpec.Clear
    private var scheduledDeadlineMs: Long? = null

    private val mutableState = MutableStateFlow(WindowDisplayState())
    val state: StateFlow<WindowDisplayState> = mutableState.asStateFlow()

    /** 获取一个页面外壳空闲降帧租约；关闭时自动退出仲裁。 */
    fun acquireScaffoldLease(
        initial: ScaffoldDisplaySpec = ScaffoldDisplaySpec(),
    ): ScaffoldDisplayLease {
        val entry = ScaffoldEntry(initial)
        if (!destroyed) {
            if (scaffoldLeases.isEmpty()) scaffoldLastTouchMs = clock()
            scaffoldLeases += entry
            reconcile()
        } else {
            entry.closed = true
        }
        return object : ScaffoldDisplayLease {
            override fun update(spec: ScaffoldDisplaySpec) {
                if (destroyed || entry.closed || entry.spec == spec) return
                entry.spec = spec
                reconcile()
            }

            override fun recordTouch() {
                if (destroyed || entry.closed) return
                scaffoldLastTouchMs = clock()
                reconcile()
            }

            override fun close() {
                if (entry.closed) return
                entry.closed = true
                if (destroyed) return
                scaffoldLeases.remove(entry)
                reconcile()
            }
        }
    }

    /** 获取一个播放器 VRR / HDR / Surface 租约；后申请的租约在过渡期按 LIFO 优先。 */
    fun acquirePlaybackLease(
        initial: PlaybackDisplaySpec = PlaybackDisplaySpec(),
        surface: VideoSurfaceFrameRatePort? = null,
    ): PlaybackDisplayLease {
        val entry = PlaybackEntry(initial, surface).apply {
            if (!initial.fullscreen) lingerUntilMs = clock() + INLINE_INTERACTION_LINGER_MS
        }
        if (!destroyed) {
            playbackLeases += entry
            reconcile()
        } else {
            entry.closed = true
        }
        return object : PlaybackDisplayLease {
            override fun update(spec: PlaybackDisplaySpec) {
                if (destroyed || entry.closed || entry.spec == spec) return
                val exitedFullscreen = entry.spec.fullscreen && !spec.fullscreen
                entry.spec = spec
                if (exitedFullscreen) {
                    entry.lingerUntilMs = maxOf(entry.lingerUntilMs, clock() + INLINE_INTERACTION_LINGER_MS)
                }
                reconcile()
            }

            override fun bumpInteraction() {
                if (destroyed || entry.closed) return
                val lingerMs = if (entry.spec.fullscreen) INTERACTION_LINGER_MS else INLINE_INTERACTION_LINGER_MS
                entry.lingerUntilMs = clock() + lingerMs
                reconcile()
            }

            override fun attachSurface(port: VideoSurfaceFrameRatePort?) {
                if (destroyed || entry.closed || entry.surface === port) return
                val previous = entry.surface
                entry.surface = port
                if (previous != null && previous === activeSurfacePort && previous !== port) {
                    previous.applySurfaceFrameRate(SurfaceFrameRateSpec.Clear)
                    activeSurfacePort = null
                    lastAppliedSurfaceSpec = SurfaceFrameRateSpec.Clear
                }
                reconcile()
            }

            override fun close() {
                if (entry.closed) return
                entry.closed = true
                if (destroyed) return
                playbackLeases.remove(entry)
                val detached = entry.surface
                entry.surface = null
                if (detached != null && detached === activeSurfacePort) {
                    detached.applySurfaceFrameRate(SurfaceFrameRateSpec.Clear)
                    activeSurfacePort = null
                    lastAppliedSurfaceSpec = SurfaceFrameRateSpec.Clear
                }
                reconcile()
            }
        }
    }

    /** 宿主窗口尺寸、面板峰值刷新率或 PiP 状态变化时由基类推送。 */
    fun onEnvironmentChanged(environment: DisplayEnvironment) {
        if (destroyed) return
        val next = sanitizeEnvironment(environment)
        if (next == env) return
        env = next
        reconcile()
    }

    /** 宿主窗口触摸唤醒：半屏播放时立即退出节能落档，保障评论区 120Hz 跟手，并节流连续 MOVE 事件。 */
    fun recordWindowTouch() {
        if (destroyed) return
        val now = clock()
        val winner = playbackLeases.lastOrNull()
        if (winner != null && !winner.spec.fullscreen) {
            val targetUntil = now + INLINE_INTERACTION_LINGER_MS
            if (winner.lingerUntilMs >= targetUntil - 200L) return
            scaffoldLastTouchMs = now
            winner.lingerUntilMs = targetUntil
            reconcile()
        } else if (winner == null && scaffoldLeases.isNotEmpty()) {
            if (lastAppliedVrr?.windowHz == 0f && now - scaffoldLastTouchMs in 0L until 200L) return
            scaffoldLastTouchMs = now
            reconcile()
        } else {
            scaffoldLastTouchMs = now
        }
    }

    /** 窗口重新获得焦点时刷新面板最大刷新率并强制重同步 VRR 状态。 */
    fun onWindowFocusChanged(hasFocus: Boolean) {
        if (destroyed || !hasFocus) return
        val reportedHz = window.readPanelMaxRefreshHz()
        if (reportedHz.isFinite() && reportedHz > 0f) {
            env = env.copy(panelMaxRefreshHz = reportedHz)
        }
        touchBoostConfigured = false
        lastAppliedVrr = null
        window.resetVrrCache()
        reconcile()
    }

    /** 宿主销毁时取消调度、释放 Surface 锁频并还原窗口 VRR / HDR 默认配置。 */
    fun onDestroy() {
        if (destroyed) return
        destroyed = true
        scheduler.cancel()
        scheduledDeadlineMs = null

        val clearedPorts = LinkedHashSet<VideoSurfaceFrameRatePort>()
        activeSurfacePort?.let(clearedPorts::add)
        playbackLeases.forEach { it.surface?.let(clearedPorts::add); it.closed = true; it.surface = null }
        scaffoldLeases.forEach { it.closed = true }
        clearedPorts.forEach { it.applySurfaceFrameRate(SurfaceFrameRateSpec.Clear) }
        activeSurfacePort = null
        lastAppliedSurfaceSpec = SurfaceFrameRateSpec.Clear
        playbackLeases.clear()
        scaffoldLeases.clear()

        if (window.isAlive) {
            if (lastAppliedVrr != null && lastAppliedVrr != WindowVrrSpec.Default) {
                window.applyVrr(WindowVrrSpec.Default)
            }
            if (lastAppliedHdr?.hdrEnabled == true) {
                window.applyHdr(WindowHdrSpec.Off)
            }
        }
        lastAppliedVrr = WindowVrrSpec.Default
        lastAppliedHdr = WindowHdrSpec.Off
        mutableState.value = WindowDisplayState()
    }

    private fun reconcile() {
        if (destroyed) return
        val now = clock()
        val winner = playbackLeases.lastOrNull()
        val (hdrSpec, danmakuAlphaScale) = resolveHdrState(winner)
        val arbitration = resolveVrrArbitration(winner, now)

        applyToPorts(arbitration.vrr, hdrSpec, arbitration.surfacePort, arbitration.surfaceSpec)
        syncScheduler(arbitration.nextDeadlineMs, now)
        mutableState.value = WindowDisplayState(
            vrrOwner = arbitration.owner,
            vrr = arbitration.vrr,
            hdr = hdrSpec,
            surface = arbitration.surfaceSpec,
            danmakuAlphaScale = danmakuAlphaScale,
            nextDeadlineMs = arbitration.nextDeadlineMs,
        )
    }

    private data class VrrArbitration(
        val owner: ActiveVrrOwner,
        val vrr: WindowVrrSpec,
        val surfacePort: VideoSurfaceFrameRatePort?,
        val surfaceSpec: SurfaceFrameRateSpec,
        val nextDeadlineMs: Long?,
    )

    private fun resolveVrrArbitration(winner: PlaybackEntry?, now: Long): VrrArbitration {
        if (env.inPip) {
            return VrrArbitration(ActiveVrrOwner.None, WindowVrrSpec.Default, null, SurfaceFrameRateSpec.Clear, null)
        }
        if (winner != null) {
            val spec = winner.spec
            if (spec.audioOnly || !spec.enabled || !env.allowLtpoVrr) {
                return VrrArbitration(
                    owner = ActiveVrrOwner.Playback,
                    vrr = WindowVrrSpec.Default,
                    surfacePort = winner.surface,
                    surfaceSpec = SurfaceFrameRateSpec.Clear,
                    nextDeadlineMs = null,
                )
            }
            val lingering = !spec.controlsOpen && now < winner.lingerUntilMs
            val decision = decidePlayerFrameRate(
                playing = spec.playing,
                interacting = spec.controlsOpen || lingering,
                fullscreen = spec.fullscreen,
                videoFrameRate = spec.videoFps,
                highRefreshDanmaku = spec.highRefreshDanmaku,
                panelMaxRefreshHz = env.panelMaxRefreshHz,
                enabled = true,
                allowLtpoVrr = true,
                danmakuActive = spec.danmakuActive,
            )
            return VrrArbitration(
                owner = ActiveVrrOwner.Playback,
                vrr = WindowVrrSpec(windowHz = decision.windowHz, powerSavingsBalanced = decision.windowHz > 0f || spec.fullscreen),
                surfacePort = winner.surface,
                surfaceSpec = SurfaceFrameRateSpec(decision.surfaceFrameRateHz, decision.fixedSourceSurface),
                nextDeadlineMs = if (lingering) winner.lingerUntilMs else null,
            )
        }
        if (scaffoldLeases.isEmpty()) {
            return VrrArbitration(ActiveVrrOwner.None, WindowVrrSpec.Default, null, SurfaceFrameRateSpec.Clear, null)
        }
        val active = scaffoldLeases.all { it.spec.enabled } && env.allowLtpoVrr
        if (!active) {
            return VrrArbitration(ActiveVrrOwner.Scaffold, WindowVrrSpec.Default, null, SurfaceFrameRateSpec.Clear, null)
        }
        val idleMs = (now - scaffoldLastTouchMs).coerceAtLeast(0L)
        val playing = scaffoldLeases.any { it.spec.backgroundPlaying }
        val fullscreen = scaffoldLeases.any { it.spec.backgroundFullscreen }
        val targetHz = targetPlaybackRefreshRate(enabled = true, idleMs = idleMs, playing = playing, fullscreen = fullscreen)
        val nextDeadline = if (idleMs < SCAFFOLD_IDLE_MS) scaffoldLastTouchMs + SCAFFOLD_IDLE_MS else null
        return VrrArbitration(
            owner = ActiveVrrOwner.Scaffold,
            vrr = WindowVrrSpec(windowHz = targetHz, powerSavingsBalanced = false),
            surfacePort = null,
            surfaceSpec = SurfaceFrameRateSpec.Clear,
            nextDeadlineMs = nextDeadline,
        )
    }

    private fun resolveHdrState(winner: PlaybackEntry?): Pair<WindowHdrSpec, Float> {
        var anyDolby = false
        var anyHdr = false
        for (entry in playbackLeases) {
            if (entry.spec.audioOnly) continue
            when (entry.spec.outputMode) {
                PlaybackVideoOutputMode.DolbyVision -> anyDolby = true
                PlaybackVideoOutputMode.Hdr -> anyHdr = true
                PlaybackVideoOutputMode.Standard -> Unit
            }
        }
        val hdrSpec = if (!anyDolby && !anyHdr) {
            WindowHdrSpec.Off
        } else {
            val unionDecision = decideHdrWindow(isHdr = anyHdr || anyDolby, isDolbyVision = anyDolby)
            WindowHdrSpec(
                hdrEnabled = unionDecision.hdrColorMode,
                desiredHeadroom = sanitizeDesiredHdrHeadroom(unionDecision.desiredHdrHeadroom),
            )
        }
        val winnerAlpha = if (winner == null || winner.spec.audioOnly) {
            1f
        } else {
            decideHdrWindow(
                isHdr = winner.spec.outputMode == PlaybackVideoOutputMode.Hdr,
                isDolbyVision = winner.spec.outputMode == PlaybackVideoOutputMode.DolbyVision,
                fullscreen = winner.spec.fullscreen,
            ).danmakuAlphaScale
        }
        return hdrSpec to winnerAlpha
    }

    private fun applyToPorts(
        vrr: WindowVrrSpec,
        hdr: WindowHdrSpec,
        targetSurfacePort: VideoSurfaceFrameRatePort?,
        targetSurfaceSpec: SurfaceFrameRateSpec,
    ) {
        if (!window.isAlive) return
        val hasAnyLease = playbackLeases.isNotEmpty() || scaffoldLeases.isNotEmpty()
        if (hasAnyLease && !touchBoostConfigured) {
            touchBoostConfigured = true
            window.configureTouchBoost()
        }
        if (activeSurfacePort !== targetSurfacePort) {
            activeSurfacePort?.applySurfaceFrameRate(SurfaceFrameRateSpec.Clear)
            activeSurfacePort = targetSurfacePort
            lastAppliedSurfaceSpec = SurfaceFrameRateSpec.Clear
        }
        if (targetSurfacePort != null && lastAppliedSurfaceSpec != targetSurfaceSpec) {
            lastAppliedSurfaceSpec = targetSurfaceSpec
            targetSurfacePort.applySurfaceFrameRate(targetSurfaceSpec)
        }
        if (lastAppliedVrr != vrr) {
            lastAppliedVrr = vrr
            window.applyVrr(vrr)
        }
        if (lastAppliedHdr != hdr) {
            lastAppliedHdr = hdr
            window.applyHdr(hdr)
        }
    }

    private fun syncScheduler(nextDeadlineMs: Long?, now: Long) {
        if (nextDeadlineMs == null) {
            if (scheduledDeadlineMs != null) {
                scheduledDeadlineMs = null
                scheduler.cancel()
            }
            return
        }
        if (scheduledDeadlineMs == nextDeadlineMs) return
        scheduledDeadlineMs = nextDeadlineMs
        val delayMs = (nextDeadlineMs - now).coerceAtLeast(1L)
        scheduler.schedule(delayMs) {
            if (!destroyed) {
                scheduledDeadlineMs = null
                reconcile()
            }
        }
    }

    private fun sanitizeEnvironment(raw: DisplayEnvironment): DisplayEnvironment {
        val maxHz = if (raw.panelMaxRefreshHz.isFinite() && raw.panelMaxRefreshHz > 0f) {
            raw.panelMaxRefreshHz
        } else {
            INTERACTION_REFRESH_HZ
        }
        return raw.copy(panelMaxRefreshHz = maxHz)
    }
}
