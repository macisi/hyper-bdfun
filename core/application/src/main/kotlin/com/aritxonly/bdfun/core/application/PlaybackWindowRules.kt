package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.VideoPoseAction
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.core.domain.poseActionForVideo
import com.aritxonly.bdfun.core.domain.shouldUsePortraitFullscreen

internal const val PENDING_ROTATION_TIMEOUT_MS = 1_500L
private const val SENSOR_DEBOUNCE_MS = 220L

internal data class PendingRotation(
    val toLandscape: Boolean,
    val sinceMs: Long,
)

/** 传感器角度象限滞回与 220ms 防抖状态机。 */
internal class GravityPoseDebouncer(
    private val clock: () -> Long,
) {
    private var pendingLandscape: Boolean? = null
    private var pendingSinceMs: Long = 0L
    var lastQuadrant: Int = -1
        private set

    fun syncInitialQuadrant(isLandscape: Boolean) {
        lastQuadrant = if (isLandscape) 1 else 0
    }

    fun resetPending() {
        pendingLandscape = null
    }

    fun onAngle(
        degrees: Int,
        fullscreen: Boolean,
        smallestWidthDp: Int,
        autoRotateAllowed: Boolean,
        orientationLocked: Boolean,
        portraitVideo: Boolean,
        portraitVideoFullscreenPortrait: Boolean,
    ): VideoPoseAction? {
        if (degrees < 0 || degrees > 359) return null
        val quadrant = when {
            degrees in 78..102 || degrees in 258..282 -> 1
            degrees in 0..24 || degrees in 156..204 || degrees in 336..359 -> 0
            else -> return null
        }
        if (!fullscreen && quadrant == 0) {
            lastQuadrant = 0
            pendingLandscape = null
            return null
        }
        if (quadrant == lastQuadrant) {
            pendingLandscape = null
            return null
        }
        val action = poseActionForVideo(
            landscape = quadrant == 1,
            fullscreen = fullscreen,
            smallestWidthDp = smallestWidthDp,
            autoRotate = autoRotateAllowed,
            orientationLocked = orientationLocked,
            portraitVideo = portraitVideo,
            portraitVideoFullscreenPortrait = portraitVideoFullscreenPortrait,
        ) ?: run {
            pendingLandscape = null
            return null
        }
        val targetLandscape = quadrant == 1
        val now = clock()
        if (pendingLandscape != targetLandscape) {
            pendingLandscape = targetLandscape
            pendingSinceMs = now
            return null
        }
        if (now - pendingSinceMs < SENSOR_DEBOUNCE_MS) return null
        lastQuadrant = quadrant
        pendingLandscape = null
        return action
    }
}

internal fun resolveIdleOrientation(env: WindowEnvironment): ScreenOrientation? {
    if (env.smallestWidthDp <= 0 || env.inMultiWindow) return null
    return if (env.hasFoldPosture || isTabletDevice(env.smallestWidthDp)) {
        ScreenOrientation.Unspecified
    } else {
        ScreenOrientation.Portrait
    }
}

internal fun resolveVideoPortraitFullscreen(video: WindowScene.Video): Boolean =
    shouldUsePortraitFullscreen(
        portraitVideo = video.portraitVideo,
        portraitVideoFullscreenPortrait = video.portraitVideoFullscreenPortrait,
        storyMode = video.storyMode,
    )

internal fun isLiveEnvLandscape(env: WindowEnvironment): Boolean =
    if (env.screenWidthDp > 0) env.screenWidthDp > env.screenHeightDp else env.isLandscapeConfig

internal fun isLiveWideSplit(live: WindowScene.Live, env: WindowEnvironment): Boolean =
    !live.portraitStream && isTabletDevice(env.smallestWidthDp) && isLiveEnvLandscape(env)

internal fun resolveVideoOrientationSpec(
    video: WindowScene.Video,
    env: WindowEnvironment,
    videoFullscreen: Boolean,
    fullscreenLocked: Boolean,
    pending: PendingRotation?,
    nowMs: Long,
): Pair<ScreenOrientation?, PendingRotation?> {
    if (env.inMultiWindow) return null to pending
    if (videoFullscreen) {
        return when {
            fullscreenLocked -> ScreenOrientation.Locked
            resolveVideoPortraitFullscreen(video) -> ScreenOrientation.Portrait
            video.autoRotate -> ScreenOrientation.SensorLandscape
            else -> ScreenOrientation.Landscape
        } to pending
    }
    if (pending != null && nowMs - pending.sinceMs < PENDING_ROTATION_TIMEOUT_MS) {
        val target = if (pending.toLandscape) ScreenOrientation.SensorLandscape else ScreenOrientation.Portrait
        return target to pending
    }
    return resolveIdleOrientation(env) to null
}

internal fun resolveLiveOrientationSpec(
    live: WindowScene.Live,
    env: WindowEnvironment,
    liveManualLandscape: Boolean,
): ScreenOrientation? {
    if (live.portraitStream) return if (env.inMultiWindow) null else ScreenOrientation.Portrait
    if (isLiveWideSplit(live, env)) return resolveIdleOrientation(env)
    if (env.inMultiWindow) return null
    return if (liveManualLandscape) {
        if (live.autoRotate) ScreenOrientation.SensorLandscape else ScreenOrientation.Landscape
    } else {
        resolveIdleOrientation(env)
    }
}

internal fun resolveWindowSystemBars(
    scene: WindowScene,
    env: WindowEnvironment,
    videoFullscreen: Boolean,
    wideFullscreen: Boolean,
): SystemBarsSpec = when (scene) {
    is WindowScene.Video -> resolveVideoSystemBars(scene, env, videoFullscreen)
    is WindowScene.Live -> resolveLiveSystemBars(scene, env, wideFullscreen)
    is WindowScene.Local -> SystemBarsSpec(
        statusBarVisible = false,
        navigationBarVisible = false,
        lightStatusBars = false,
        lightNavigationBars = false,
        transientBySwipe = true,
    )
}

private fun resolveVideoSystemBars(
    video: WindowScene.Video,
    env: WindowEnvironment,
    videoFullscreen: Boolean,
): SystemBarsSpec = when {
    videoFullscreen && video.storyMode -> SystemBarsSpec(
        statusBarVisible = true,
        navigationBarVisible = true,
        lightStatusBars = false,
        lightNavigationBars = false,
        transientBySwipe = true,
    )
    videoFullscreen -> SystemBarsSpec(
        statusBarVisible = false,
        navigationBarVisible = false,
        lightStatusBars = false,
        lightNavigationBars = false,
        transientBySwipe = true,
    )
    video.immersiveStatusBar -> SystemBarsSpec(
        statusBarVisible = false,
        navigationBarVisible = true,
        lightStatusBars = false,
        lightNavigationBars = !env.darkPageTheme,
        transientBySwipe = true,
    )
    else -> SystemBarsSpec(
        statusBarVisible = true,
        navigationBarVisible = true,
        lightStatusBars = video.splitPanes && !env.darkPageTheme,
        lightNavigationBars = !env.darkPageTheme,
        transientBySwipe = false,
    )
}

private fun resolveLiveSystemBars(
    live: WindowScene.Live,
    env: WindowEnvironment,
    wideFullscreen: Boolean,
): SystemBarsSpec {
    val wideSplit = isLiveWideSplit(live, env)
    val envLandscape = isLiveEnvLandscape(env)
    val hide = (!live.portraitStream && envLandscape && !wideSplit) || (wideSplit && wideFullscreen)
    return SystemBarsSpec(
        statusBarVisible = !hide,
        navigationBarVisible = !hide,
        lightStatusBars = false,
        lightNavigationBars = false,
        transientBySwipe = hide,
    )
}
