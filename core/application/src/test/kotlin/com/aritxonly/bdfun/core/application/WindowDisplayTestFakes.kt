package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.testing.FakeClock

internal class FakeWindowDisplayPort(
    var panelMaxHz: Float = 120f,
    override var isAlive: Boolean = true,
) : WindowDisplayPort {
    var touchBoostCount: Int = 0
        private set
    var vrrCacheResetCount: Int = 0
        private set
    val vrrHistory = mutableListOf<WindowVrrSpec>()
    val hdrHistory = mutableListOf<WindowHdrSpec>()

    override fun configureTouchBoost() {
        touchBoostCount++
    }

    override fun resetVrrCache() {
        vrrCacheResetCount++
    }

    override fun readPanelMaxRefreshHz(): Float = panelMaxHz

    override fun applyVrr(spec: WindowVrrSpec) {
        vrrHistory += spec
    }

    override fun applyHdr(spec: WindowHdrSpec) {
        hdrHistory += spec
    }

    fun clearHistory() {
        vrrHistory.clear()
        hdrHistory.clear()
    }
}

internal class FakeDisplayScheduler(
    private val clock: FakeClock,
) : DisplaySchedulerPort {
    private var dueAtMs: Long? = null
    private var pendingTask: (() -> Unit)? = null
    var scheduleCalls: Int = 0
        private set
    var cancelCalls: Int = 0
        private set

    val hasPending: Boolean get() = pendingTask != null

    override fun schedule(delayMs: Long, task: () -> Unit) {
        scheduleCalls++
        dueAtMs = clock() + delayMs
        pendingTask = task
    }

    override fun cancel() {
        if (pendingTask != null) cancelCalls++
        dueAtMs = null
        pendingTask = null
    }

    fun advanceAndRun(deltaMs: Long) {
        val target = clock() + deltaMs
        while (true) {
            val due = dueAtMs
            val task = pendingTask
            if (due == null || task == null || due > target) {
                clock.set(target)
                return
            }
            clock.set(due)
            dueAtMs = null
            pendingTask = null
            task()
        }
    }
}

internal class FakeSurfaceFrameRatePort : VideoSurfaceFrameRatePort {
    val history = mutableListOf<SurfaceFrameRateSpec>()

    override fun applySurfaceFrameRate(spec: SurfaceFrameRateSpec) {
        history += spec
    }

    fun clearHistory() {
        history.clear()
    }
}
