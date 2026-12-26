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
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.core.domain.VideoPoseAction
import com.aritxonly.bdfun.core.domain.poseActionForVideo

internal class VideoOrientationTracker(
    private val activity: Activity,
    private val isFullscreen: () -> Boolean,
    private val isOrientationLocked: () -> Boolean,
    private val isPortraitVideo: () -> Boolean,
    private val portraitVideoFullscreenPortrait: () -> Boolean,
    private val autoRotateAllowed: () -> Boolean,
    private val onEnterPortraitFullscreen: () -> Unit,
) {
    private var orientationListener: OrientationEventListener? = null
    private var pendingLandscape: Boolean? = null
    private var pendingSince = 0L
    private var rotationLockedCached = false
    private var rotationLockObserver: ContentObserver? = null
    private var lastQuadrant: Int = -1

    fun refreshSystemRotationLock() {
        rotationLockedCached = readSystemRotationLocked()
    }

    fun isSystemRotationLocked(): Boolean = rotationLockedCached

    fun start() {
        if (orientationListener != null) return
        startRotationLockObserver()
        lastQuadrant = if (
            activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) 1 else 0
        orientationListener = object : OrientationEventListener(
            activity,
            SensorManager.SENSOR_DELAY_UI,
        ) {
            override fun onOrientationChanged(orientation: Int) {
                handleOrientationSample(orientation)
            }
        }.also { it.enable() }
        if (BuildConfig.DEBUG) {
            Log.d("ROTDBG", "orientation listener enabled")
        }
    }

    fun stop() {
        orientationListener?.disable()
        orientationListener = null
        pendingLandscape = null
        stopRotationLockObserver()
    }

    private fun handleOrientationSample(orientation: Int) {
        if (orientation == OrientationEventListener.ORIENTATION_UNKNOWN) return
        val landscape = orientation in 78..102 || orientation in 258..282
        val portrait = orientation in 0..24 || orientation in 156..204 || orientation in 336..359
        val quadrant = when {
            landscape -> 1
            portrait -> 0
            else -> return
        }
        val fullscreen = isFullscreen()
        if (!fullscreen && quadrant == 0) {
            lastQuadrant = 0
            pendingLandscape = null
            return
        }
        if (quadrant == lastQuadrant) {
            pendingLandscape = null
            return
        }
        val action = poseActionForVideo(
            landscape = quadrant == 1,
            fullscreen = fullscreen,
            smallestWidthDp = activity.resources.configuration.smallestScreenWidthDp,
            autoRotate = autoRotateAllowed(),
            orientationLocked = isOrientationLocked(),
            portraitVideo = isPortraitVideo(),
            portraitVideoFullscreenPortrait = portraitVideoFullscreenPortrait(),
        )
        if (action == null) {
            pendingLandscape = null
            return
        }
        val target = quadrant == 1
        if (pendingLandscape != target) {
            pendingLandscape = target
            pendingSince = System.currentTimeMillis()
            return
        }
        if (System.currentTimeMillis() - pendingSince < 220) return
        lastQuadrant = quadrant
        applyPoseAction(action, orientation)
    }

    private fun applyPoseAction(action: VideoPoseAction, orientation: Int) {
        when (action) {
            VideoPoseAction.EnterPortraitFullscreen -> {
                if (BuildConfig.DEBUG) {
                    Log.d("ROTDBG", "enter portrait fullscreen directly (angle=$orientation)")
                }
                onEnterPortraitFullscreen()
            }
            VideoPoseAction.RequestLandscape -> requestOrientation(
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, orientation,
            )
            VideoPoseAction.RequestPortrait -> requestOrientation(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, orientation,
            )
        }
    }

    private fun requestOrientation(requested: Int, orientation: Int) {
        if (activity.requestedOrientation != requested) {
            if (BuildConfig.DEBUG) {
                Log.d("ROTDBG", "apply requestedOrientation=$requested (angle=$orientation)")
            }
            activity.requestedOrientation = requested
        }
    }

    private fun readSystemRotationLocked(): Boolean = runCatching {
        Settings.System.getInt(
            activity.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            1,
        ) == 0
    }.getOrDefault(false)

    private fun startRotationLockObserver() {
        if (rotationLockObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                rotationLockedCached = readSystemRotationLocked()
            }
        }
        rotationLockObserver = observer
        runCatching {
            activity.contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
                false,
                observer,
            )
        }
    }

    private fun stopRotationLockObserver() {
        rotationLockObserver?.let { runCatching { activity.contentResolver.unregisterContentObserver(it) } }
        rotationLockObserver = null
    }
}
