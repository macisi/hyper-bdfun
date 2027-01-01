package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.HDR_HEADROOM_SYSTEM_DEFAULT
import com.aritxonly.bdfun.core.domain.INTERACTION_REFRESH_HZ
import com.aritxonly.bdfun.core.domain.isTabletDevice

/** 宿主物理窗口显示环境（由宿主 Activity / Window 驱动，不受分栏局部 Configuration 覆写）。 */
data class DisplayEnvironment(
    val smallestWidthDp: Int = 0,
    val panelMaxRefreshHz: Float = INTERACTION_REFRESH_HZ,
    val inPip: Boolean = false,
) {
    val allowLtpoVrr: Boolean get() = !isTabletDevice(smallestWidthDp)
}

/** 窗口级 VRR 期望写入规格；[windowHz] 为 0f 表示交还系统默认调度。 */
data class WindowVrrSpec(
    val windowHz: Float = 0f,
    val powerSavingsBalanced: Boolean = false,
) {
    companion object {
        val Default = WindowVrrSpec()
    }
}

/** 窗口级 HDR 期望写入规格；基线快照与还原由平台适配器私密持有。 */
data class WindowHdrSpec(
    val hdrEnabled: Boolean = false,
    val desiredHeadroom: Float = HDR_HEADROOM_SYSTEM_DEFAULT,
) {
    companion object {
        val Off = WindowHdrSpec()
    }
}

/** 视频 Surface 级帧率投票规格；[frameRateHz] <= 0f 或 ![fixedSource] 表示清除锁频。 */
data class SurfaceFrameRateSpec(
    val frameRateHz: Float = 0f,
    val fixedSource: Boolean = false,
) {
    companion object {
        val Clear = SurfaceFrameRateSpec()
    }
}

/** 页面外壳（`Modifier.smartRefresh`）提交的空闲降帧租约输入。 */
data class ScaffoldDisplaySpec(
    val enabled: Boolean = true,
    val backgroundPlaying: Boolean = false,
    val backgroundFullscreen: Boolean = false,
)

/** 播放器（在线播放页与本地视频页共用）提交的显示租约输入。 */
data class PlaybackDisplaySpec(
    val enabled: Boolean = true,
    val fullscreen: Boolean = false,
    val playing: Boolean = false,
    val controlsOpen: Boolean = false,
    val audioOnly: Boolean = false,
    val videoFps: Float = 0f,
    val danmakuActive: Boolean = false,
    val highRefreshDanmaku: Boolean = false,
    val outputMode: PlaybackVideoOutputMode = PlaybackVideoOutputMode.Standard,
)

/** 当前实际主导窗口 VRR 写入的租约类型。 */
enum class ActiveVrrOwner { None, Scaffold, Playback }

/** 单窗口显示协调器对外发布的只读裁决投影。 */
data class WindowDisplayState(
    val vrrOwner: ActiveVrrOwner = ActiveVrrOwner.None,
    val vrr: WindowVrrSpec = WindowVrrSpec.Default,
    val hdr: WindowHdrSpec = WindowHdrSpec.Off,
    val surface: SurfaceFrameRateSpec = SurfaceFrameRateSpec.Clear,
    val danmakuAlphaScale: Float = 1f,
    val nextDeadlineMs: Long? = null,
)

/** 唯一面向 Android Window 显示硬件的出站端口。 */
interface WindowDisplayPort {
    val isAlive: Boolean
    fun configureTouchBoost()
    fun readPanelMaxRefreshHz(): Float
    /** 窗口重获焦点时清空平台适配器局部 VRR 缓存，确保下一次 [applyVrr] 真正重下发硬件。 */
    fun resetVrrCache() {}
    fun applyVrr(spec: WindowVrrSpec)
    fun applyHdr(spec: WindowHdrSpec)
}

/** 视频 Surface 帧率投票端口（由在线输出与本地控制器共用）。 */
fun interface VideoSurfaceFrameRatePort {
    fun applySurfaceFrameRate(spec: SurfaceFrameRateSpec)
}

/** 单槽位一次性精确调度端口，替代轮询与外部协程延迟。 */
interface DisplaySchedulerPort {
    fun schedule(delayMs: Long, task: () -> Unit)
    fun cancel()
}

/** 页面外壳显示租约句柄。 */
interface ScaffoldDisplayLease : AutoCloseable {
    fun update(spec: ScaffoldDisplaySpec)
    fun recordTouch()
    override fun close()
}

/** 播放器显示租约句柄。 */
interface PlaybackDisplayLease : AutoCloseable {
    fun update(spec: PlaybackDisplaySpec)
    fun bumpInteraction()
    fun attachSurface(port: VideoSurfaceFrameRatePort?)
    override fun close()
}
