package com.aritxonly.bdfun.playback

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.database.ContentObserver
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.OrientationEventListener
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aritxonly.bdfun.BdFunActivity
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.LocalVideoActivity
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.application.OrientationSensorPort
import com.aritxonly.bdfun.core.application.PlaybackWindowCoordinator
import com.aritxonly.bdfun.core.application.PlaybackWindowPort
import com.aritxonly.bdfun.core.application.ScreenOrientation
import com.aritxonly.bdfun.core.application.SystemBarsSpec
import com.aritxonly.bdfun.core.application.WindowEnvironment
import com.aritxonly.bdfun.core.application.WindowLogger
import com.aritxonly.bdfun.core.application.WindowScene

/** 全仓唯一的播放页窗口朝向与系统栏平台适配器。 */
internal class AndroidPlaybackWindowAdapter(
    private val activity: BdFunActivity,
) : PlaybackWindowPort {
    override val isAlive: Boolean
        get() = !activity.isFinishing && !activity.isDestroyed

    override fun applyOrientation(orientation: ScreenOrientation) {
        val target = orientation.toAndroidOrientation()
        if (activity.requestedOrientation != target) {
            activity.requestedOrientation = target
        }
    }

    override fun applySystemBars(spec: SystemBarsSpec) {
        val window = activity.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = if (spec.transientBySwipe) {
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        }
        if (spec.statusBarVisible) {
            controller.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        if (spec.navigationBarVisible) {
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        }
        controller.isAppearanceLightStatusBars = spec.lightStatusBars
        controller.isAppearanceLightNavigationBars = spec.lightNavigationBars
    }

    fun readEnvironment(
        config: Configuration = activity.resources.configuration,
        inMultiWindow: Boolean = activity.isInMultiWindowMode,
        inPip: Boolean = activity.isInPictureInPictureMode,
    ): WindowEnvironment = WindowEnvironment(
        smallestWidthDp = config.smallestScreenWidthDp,
        screenWidthDp = config.screenWidthDp,
        screenHeightDp = config.screenHeightDp,
        isLandscapeConfig = config.orientation == Configuration.ORIENTATION_LANDSCAPE,
        hasFoldPosture = activity.hasFoldPosture,
        inMultiWindow = inMultiWindow,
        inPip = inPip,
        darkPageTheme = activity.usesAppDarkTheme(config),
    )
}

/** 极薄封装重力感应与系统方向锁 ContentObserver。 */
internal class AndroidOrientationSensorAdapter(
    private val activity: Activity,
) : OrientationSensorPort {
    private var angleListener: OrientationEventListener? = null
    private var lockObserver: ContentObserver? = null

    override fun readSystemRotationLocked(): Boolean = runCatching {
        Settings.System.getInt(
            activity.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            1,
        ) == 0
    }.getOrDefault(false)

    override fun startLockObserver(onChanged: (Boolean) -> Unit) {
        if (lockObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                onChanged(readSystemRotationLocked())
            }
        }
        lockObserver = observer
        runCatching {
            activity.contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
                false,
                observer,
            )
        }
    }

    override fun stopLockObserver() {
        lockObserver?.let { runCatching { activity.contentResolver.unregisterContentObserver(it) } }
        lockObserver = null
    }

    override fun startAngleSensor(onAngle: (Int) -> Unit) {
        if (angleListener != null) return
        angleListener = object : OrientationEventListener(activity, SensorManager.SENSOR_DELAY_UI) {
            override fun onOrientationChanged(orientation: Int) {
                onAngle(orientation)
            }
        }.also { it.enable() }
    }

    override fun stopAngleSensor() {
        angleListener?.disable()
        angleListener = null
    }
}

internal fun VideoActivity.createVideoWindowCoordinator(
    adapter: AndroidPlaybackWindowAdapter,
): PlaybackWindowCoordinator = PlaybackWindowCoordinator(
    initialScene = WindowScene.Video(),
    initialEnvironment = adapter.readEnvironment(),
    window = adapter,
    sensor = AndroidOrientationSensorAdapter(this),
    logger = if (BuildConfig.DEBUG) WindowLogger { tag, msg -> Log.d(tag, msg) } else null,
)

internal fun LiveRoomActivity.createLiveWindowCoordinator(
    adapter: AndroidPlaybackWindowAdapter,
): PlaybackWindowCoordinator = PlaybackWindowCoordinator(
    initialScene = WindowScene.Live(),
    initialEnvironment = adapter.readEnvironment(),
    window = adapter,
    logger = if (BuildConfig.DEBUG) WindowLogger { tag, msg -> Log.d(tag, msg) } else null,
)

internal fun LocalVideoActivity.createLocalWindowCoordinator(
    adapter: AndroidPlaybackWindowAdapter,
): PlaybackWindowCoordinator = PlaybackWindowCoordinator(
    initialScene = WindowScene.Local(),
    initialEnvironment = adapter.readEnvironment(),
    window = adapter,
    logger = if (BuildConfig.DEBUG) WindowLogger { tag, msg -> Log.d(tag, msg) } else null,
)

private fun ScreenOrientation.toAndroidOrientation(): Int = when (this) {
    ScreenOrientation.Unspecified -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    ScreenOrientation.Portrait -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    ScreenOrientation.Landscape -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    ScreenOrientation.SensorLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    ScreenOrientation.Locked -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
}
