package com.aritxonly.bdfun.infra.playback

import android.content.ComponentCallbacks2
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.upstream.DefaultAllocator
import com.aritxonly.bdfun.core.domain.buffering.BufferInput
import com.aritxonly.bdfun.core.domain.buffering.BufferSession
import com.aritxonly.bdfun.core.domain.buffering.VideoBufferProvider
import java.lang.ref.WeakReference

/** 只控制加载许可；Media3 保留音视频同步、数据请求与 allocator 生命周期。 */
@OptIn(UnstableApi::class)
internal class StrategyLoadControl(
    private val session: BufferSession,
    private val diagnosticLog: ((String) -> Unit)? = null,
    private val network: PlaybackNetworkMonitor? = null,
    private val pool: DefaultAllocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
) : DefaultLoadControl(
    pool,
    // 即使覆盖加载决策，父类仍要求最小缓冲不小于卡顿恢复门槛。
    3_000,
    3_000,
    180_000,
    180_000,
    1_000,
    1_000,
    3_000,
    3_000,
    VideoBufferProvider.MAX_BUFFER_BYTES,
    false,
    false,
    0,
    false,
) {
    private val byteLimit get() = network?.byteLimit ?: VideoBufferProvider.MAX_BUFFER_BYTES
    private var lastDiagnosticMs = 0L
    @Volatile private var prepared = false
    @Volatile private var activePlayback = false
    @Volatile private var trimmedBudgetBytes: Int? = null
    @Volatile var automaticVideoQuality: Boolean = false
    @Volatile var videoTrackEnabled: Boolean = true

    @Volatile
    var currentTargetBufferBytes: Int = byteLimit
        private set

    init {
        register(this)
    }

    override fun onPrepared(playerId: PlayerId) {
        prepared = true
        super.onPrepared(playerId)
    }

    override fun onStopped(playerId: PlayerId) {
        prepared = false
        activePlayback = false
        super.onStopped(playerId)
    }

    override fun onReleased(playerId: PlayerId) {
        prepared = false
        activePlayback = false
        unregister(this)
        super.onReleased(playerId)
    }

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        prepared = true
        val wasActive = activePlayback
        activePlayback = parameters.playWhenReady
        if (!wasActive && parameters.playWhenReady && trimmedBudgetBytes == 0) {
            // 非活跃预加载被压到 0 后真正起播时解除 0 封锁；已在播期间收紧的上限须等待显式恢复前台。
            trimmedBudgetBytes = null
        }
        val bytes = pool.totalBytesAllocated
        val rawLimit = byteLimit
        val limit = trimmedBudgetBytes?.let { minOf(rawLimit, it) } ?: rawLimit
        val constrained = network?.constrained == true
        currentTargetBufferBytes = limit
        pool.setTargetBufferSize(limit)
        val decision = session.decide(
            BufferInput(
                parameters.bufferedDurationUs / 1_000,
                parameters.playbackSpeed,
                bytes,
                parameters.playWhenReady,
                limit,
                constrained,
                automaticVideo = automaticVideoQuality && videoTrackEnabled,
            ),
        )
        if (diagnosticLog != null) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastDiagnosticMs >= 5_000) {
                lastDiagnosticMs = now
                diagnosticLog.invoke(
                    "load allowed=${decision.shouldLoad} bufferedMs=${parameters.bufferedDurationUs / 1_000} " +
                        "lowMs=${decision.lowWaterMediaMs} targetMs=${decision.targetMediaMs} " +
                        "allocatedBytes=$bytes limit=$limit constrained=$constrained",
                )
            }
        }
        return decision.shouldLoad
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        val speed = parameters.playbackSpeed.coerceAtLeast(0.1f)
        val bufferedWallMs = parameters.bufferedDurationUs / 1_000 / speed
        val effectiveLimit = trimmedBudgetBytes?.let { minOf(byteLimit, it) } ?: byteLimit
        // 达到字节预算也须允许播放，避免高码率下永远等不到时间门槛。
        return bufferedWallMs >= (if (parameters.rebuffering) 3_000 else 1_000) ||
            pool.totalBytesAllocated >= effectiveLimit
    }

    /**
     * 响应系统内存压力：
     * - 非活跃/未起播的预加载实例直接释放全部空闲缓冲并把预算压到 0；
     * - 正在播放（如后台音频）的实例仅按压力等级收紧上限，避免卡断声音。
     */
    @Suppress("DEPRECATION")
    fun trimMemory(level: Int): Int {
        val limit = byteLimit
        val critical = level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        val hiddenOrBackground = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        val lowRunning = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW &&
            level < ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN

        val target = when {
            !prepared || !activePlayback -> when {
                critical || hiddenOrBackground -> 0
                lowRunning -> limit / 4
                else -> return currentTargetBufferBytes
            }
            critical -> minOf(limit / 4, CRITICAL_ACTIVE_CAP_BYTES)
            hiddenOrBackground -> minOf(limit / 2, HIDDEN_ACTIVE_CAP_BYTES)
            lowRunning -> (limit / 2).coerceAtLeast(minOf(limit, MIN_ACTIVE_CAP_BYTES))
            else -> return currentTargetBufferBytes
        }
        trimmedBudgetBytes = target
        currentTargetBufferBytes = target
        pool.setTargetBufferSize(target)
        pool.trim()
        return target
    }

    /** 回到前台时恢复完整缓冲上限。 */
    fun restoreMemoryBudget() {
        trimmedBudgetBytes = null
        val limit = byteLimit
        currentTargetBufferBytes = limit
        pool.setTargetBufferSize(limit)
    }

    companion object {
        private const val MIB = 1024 * 1024
        private const val HIDDEN_ACTIVE_CAP_BYTES = 48 * MIB
        private const val CRITICAL_ACTIVE_CAP_BYTES = 16 * MIB
        private const val MIN_ACTIVE_CAP_BYTES = 24 * MIB

        private val instances = mutableListOf<WeakReference<StrategyLoadControl>>()

        private fun register(instance: StrategyLoadControl) {
            synchronized(instances) {
                instances.removeAll { it.get() == null || it.get() === instance }
                instances += WeakReference(instance)
            }
        }

        private fun unregister(instance: StrategyLoadControl) {
            synchronized(instances) {
                instances.removeAll { it.get() == null || it.get() === instance }
            }
        }

        internal fun trimAll(level: Int) {
            val active = synchronized(instances) {
                instances.removeAll { it.get() == null }
                instances.mapNotNull { it.get() }
            }
            active.forEach { it.trimMemory(level) }
        }

        internal fun restoreAll() {
            val active = synchronized(instances) {
                instances.removeAll { it.get() == null }
                instances.mapNotNull { it.get() }
            }
            active.forEach { it.restoreMemoryBudget() }
        }

        internal fun trackedCountForTest(): Int = synchronized(instances) {
            instances.removeAll { it.get() == null }
            instances.size
        }

        internal fun clearRegistryForTest() {
            synchronized(instances) { instances.clear() }
        }
    }
}

/** 供 app 进程级 `onTrimMemory` 触发播放器缓冲修剪。 */
fun trimStrategyLoadControlMemory(level: Int) {
    StrategyLoadControl.trimAll(level)
}

/** 供 app 回到前台时恢复播放器缓冲预算上限。 */
fun restoreStrategyLoadControlMemory() {
    StrategyLoadControl.restoreAll()
}
