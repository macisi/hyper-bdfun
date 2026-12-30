package com.aritxonly.bdfun.core.application

import kotlinx.coroutines.flow.StateFlow

/** 窗口期望朝向，映射到平台 ActivityInfo.SCREEN_ORIENTATION_*。 */
enum class ScreenOrientation {
    Unspecified,
    Portrait,
    Landscape,
    SensorLandscape,
    Locked,
}

/** 系统栏（状态栏与导航栏）显隐、前景色与手势交互规格。 */
data class SystemBarsSpec(
    val statusBarVisible: Boolean,
    val navigationBarVisible: Boolean,
    val lightStatusBars: Boolean,
    val lightNavigationBars: Boolean,
    val transientBySwipe: Boolean,
)

/** 宿主物理窗口环境快照，由 Activity 回调统一推入。 */
data class WindowEnvironment(
    val smallestWidthDp: Int = 0,
    val screenWidthDp: Int = 0,
    val screenHeightDp: Int = 0,
    val isLandscapeConfig: Boolean = false,
    val hasFoldPosture: Boolean = false,
    val inMultiWindow: Boolean = false,
    val inPip: Boolean = false,
    val darkPageTheme: Boolean = true,
)

/** 宿主业务场景描述（编译期隔离 Video / Live / Local 三类窗口策略）。 */
sealed interface WindowScene {
    data class Video(
        val portraitVideo: Boolean = false,
        val storyMode: Boolean = false,
        val autoRotate: Boolean = true,
        val autoFullscreen: Boolean = false,
        val portraitVideoFullscreenPortrait: Boolean = true,
        val immersiveStatusBar: Boolean = false,
        val splitPanes: Boolean = false,
    ) : WindowScene

    data class Live(
        val portraitStream: Boolean = false,
        val autoRotate: Boolean = true,
    ) : WindowScene

    data class Local(
        val mediaKey: String = "",
        val videoWidth: Int = 0,
        val videoHeight: Int = 0,
    ) : WindowScene
}

/** 窗口协调器对外发布的只读裁决状态。 */
data class PlaybackWindowState(
    val fullscreen: Boolean = false,
    val fullscreenLocked: Boolean = false,
    val orientationLocked: Boolean = false,
    val portraitFullscreen: Boolean = false,
    val wideSplit: Boolean = false,
    val wideFullscreen: Boolean = false,
    val appliedOrientation: ScreenOrientation? = null,
    val systemBars: SystemBarsSpec? = null,
    val sensorTracking: Boolean = false,
    val backHandlesWindowExit: Boolean = false,
)

/** 全进程播放页唯一的朝向与系统栏写入出口。 */
interface PlaybackWindowPort {
    val isAlive: Boolean
    fun applyOrientation(orientation: ScreenOrientation)
    fun applySystemBars(spec: SystemBarsSpec)
}

/** 重力感应与系统方向锁观察端口，仅启用传感器旋转的宿主注入。 */
interface OrientationSensorPort {
    fun readSystemRotationLocked(): Boolean
    fun startLockObserver(onChanged: (Boolean) -> Unit)
    fun stopLockObserver()
    fun startAngleSensor(onAngle: (Int) -> Unit)
    fun stopAngleSensor()
}

/** 窗口朝向调试日志端口。 */
fun interface WindowLogger {
    fun log(tag: String, message: String)
}
