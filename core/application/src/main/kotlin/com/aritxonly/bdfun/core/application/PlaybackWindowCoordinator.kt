package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.VideoPoseAction
import com.aritxonly.bdfun.core.domain.fullscreenAfterVideoRotation
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.core.domain.shouldAutoLandscape
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 统一仲裁点播、直播与本地视频窗口的全屏、方向锁、重力感应与系统栏状态。
 */
class PlaybackWindowCoordinator(
    initialScene: WindowScene,
    initialEnvironment: WindowEnvironment,
    private val window: PlaybackWindowPort,
    private val sensor: OrientationSensorPort? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val logger: WindowLogger? = null,
) {
    private var scene: WindowScene = initialScene
    private var env: WindowEnvironment = initialEnvironment
    private var resumed: Boolean = false
    private var destroyed: Boolean = false
    private var systemRotationLocked: Boolean = false
    private var lockObserverActive: Boolean = false
    private var angleSensorActive: Boolean = false

    private var videoFullscreen: Boolean = (initialScene as? WindowScene.Video)?.storyMode == true
    private var fullscreenLocked: Boolean = false
    private var pendingRotation: PendingRotation? = null
    private var lastEvaluatedLandscape: Boolean = initialEnvironment.isLandscapeConfig
    private var lastEvaluatedSmallestWidthDp: Int = initialEnvironment.smallestWidthDp

    private var wideFullscreen: Boolean = false
    private var liveManualLandscape: Boolean = false
    private var orientedMediaKey: String = ""

    private var lastAppliedOrientation: ScreenOrientation? = null
    private var lastAppliedBars: SystemBarsSpec? = null

    private val debouncer = GravityPoseDebouncer(clock)
    private val mutableState = MutableStateFlow(PlaybackWindowState())
    val state: StateFlow<PlaybackWindowState> = mutableState.asStateFlow()

    fun onCreate() {
        if (destroyed) return
        reconcile(forceSync = true)
    }

    fun onResume() {
        if (destroyed) return
        resumed = true
        sensor?.let { systemRotationLocked = it.readSystemRotationLocked() }
        reconcile()
    }

    fun onPause() {
        if (destroyed) return
        resumed = false
        pendingRotation = null
        debouncer.resetPending()
        stopSensors()
        publishState()
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        if (!hasFocus || destroyed) return
        lastAppliedBars = null
        reconcile()
    }

    fun onEnvironmentChanged(environment: WindowEnvironment) {
        if (destroyed) return
        val prevEnv = env
        env = environment
        if (environment.inPip || environment.inMultiWindow) pendingRotation = null
        val exitedPip = prevEnv.inPip && !environment.inPip
        if (exitedPip) {
            lastAppliedOrientation = null
            lastAppliedBars = null
        }
        reconcileOnEnvironmentChange(environment)
        reconcile(forceSync = exitedPip)
    }

    fun onDestroy() {
        if (destroyed) return
        destroyed = true
        resumed = false
        pendingRotation = null
        debouncer.resetPending()
        stopSensors()
    }

    fun updateScene(scene: WindowScene) {
        if (destroyed) return
        require(this.scene::class == scene::class) {
            "PlaybackWindowCoordinator 不能切换场景类型: ${this.scene::class.simpleName} -> ${scene::class.simpleName}"
        }
        val prev = this.scene
        this.scene = scene
        when {
            prev is WindowScene.Video && scene is WindowScene.Video -> {
                if (!prev.storyMode && scene.storyMode) videoFullscreen = true
            }
            scene is WindowScene.Local -> applyLocalAutoOrientationIfNeeded(scene)
        }
        reconcile()
    }

    fun setFullscreen(fullscreen: Boolean) {
        if (destroyed) return
        pendingRotation = null
        when (val current = scene) {
            is WindowScene.Video -> {
                videoFullscreen = fullscreen
                if (!fullscreen) fullscreenLocked = false
            }
            is WindowScene.Live -> setLiveFullscreen(current, fullscreen)
            is WindowScene.Local -> Unit
        }
        reconcile()
    }

    /** 从任意比例视频详情页原子切入竖屏信息流，避免置 `fullscreen` 时因 `storyMode` 未同步而短暂请求横屏。 */
    fun enterStoryMode() {
        if (destroyed) return
        val current = scene as? WindowScene.Video ?: return
        pendingRotation = null
        fullscreenLocked = false
        scene = current.copy(storyMode = true)
        videoFullscreen = true
        reconcile()
    }

    fun setFullscreenLocked(locked: Boolean) {
        if (destroyed || scene !is WindowScene.Video) return
        val effective = locked && videoFullscreen
        if (fullscreenLocked == effective) return
        fullscreenLocked = effective
        debouncer.resetPending()
        reconcile()
    }

    fun toggleOrientation() {
        if (destroyed) return
        when (val current = scene) {
            is WindowScene.Video -> setFullscreen(!videoFullscreen)
            is WindowScene.Live -> {
                val wideSplit = isLiveWideSplit(current, env)
                val targetFullscreen = if (wideSplit) !wideFullscreen else !env.isLandscapeConfig
                setLiveFullscreen(current, targetFullscreen)
                reconcile()
            }
            is WindowScene.Local -> {
                val next = if (env.isLandscapeConfig) ScreenOrientation.Portrait else ScreenOrientation.SensorLandscape
                reconcile(explicitOrientation = next)
            }
        }
    }

    fun handleBack(): Boolean {
        if (destroyed || env.inPip) return false
        return when (val current = scene) {
            is WindowScene.Video -> {
                if (current.storyMode || !videoFullscreen) return false
                setFullscreen(false)
                true
            }
            is WindowScene.Live -> handleLiveBack(current)
            is WindowScene.Local -> false
        }
    }

    private fun reconcileOnEnvironmentChange(environment: WindowEnvironment) {
        val current = scene
        if (current !is WindowScene.Video) return
        pendingRotation?.let { pending ->
            if (environment.isLandscapeConfig == pending.toLandscape ||
                clock() - pending.sinceMs >= PENDING_ROTATION_TIMEOUT_MS
            ) {
                pendingRotation = null
            }
        }
        val sizeOrOriChanged = environment.isLandscapeConfig != lastEvaluatedLandscape ||
            environment.smallestWidthDp != lastEvaluatedSmallestWidthDp
        if (!sizeOrOriChanged || current.storyMode || environment.inPip) return
        lastEvaluatedLandscape = environment.isLandscapeConfig
        lastEvaluatedSmallestWidthDp = environment.smallestWidthDp
        val rotated = fullscreenAfterVideoRotation(
            landscape = environment.isLandscapeConfig,
            smallestWidthDp = environment.smallestWidthDp,
            autoRotate = current.autoRotate,
            autoFullscreen = current.autoFullscreen,
            portraitFullscreen = resolveVideoPortraitFullscreen(current),
        ) ?: return
        videoFullscreen = rotated
        if (!rotated) fullscreenLocked = false
    }

    private fun setLiveFullscreen(current: WindowScene.Live, fullscreen: Boolean) {
        if (isLiveWideSplit(current, env)) {
            wideFullscreen = fullscreen
            liveManualLandscape = false
            return
        }
        wideFullscreen = false
        liveManualLandscape = fullscreen && !current.portraitStream
    }

    private fun handleLiveBack(current: WindowScene.Live): Boolean {
        if (isLiveWideSplit(current, env) && wideFullscreen) {
            wideFullscreen = false
            reconcile()
            return true
        }
        if (env.isLandscapeConfig && !isTabletDevice(env.smallestWidthDp)) {
            liveManualLandscape = false
            reconcile(explicitOrientation = ScreenOrientation.Portrait)
            return true
        }
        return false
    }

    private fun applyLocalAutoOrientationIfNeeded(local: WindowScene.Local) {
        if (local.mediaKey.isBlank() || local.mediaKey == orientedMediaKey) return
        val autoLandscape = shouldAutoLandscape(
            local.videoWidth,
            local.videoHeight,
            isTabletDevice(env.smallestWidthDp),
        ) ?: return
        orientedMediaKey = local.mediaKey
        val next = if (autoLandscape) ScreenOrientation.SensorLandscape else ScreenOrientation.Portrait
        reconcile(explicitOrientation = next)
    }

    private fun reconcile(
        forceSync: Boolean = false,
        explicitOrientation: ScreenOrientation? = null,
    ) {
        syncSensors()
        val desiredOrientation = explicitOrientation ?: resolveDesiredOrientation()
        val desiredBars = resolveWindowSystemBars(scene, env, videoFullscreen, wideFullscreen)
        if (!destroyed && window.isAlive && !env.inPip) {
            if (desiredOrientation != null && (forceSync || desiredOrientation != lastAppliedOrientation)) {
                lastAppliedOrientation = desiredOrientation
                window.applyOrientation(desiredOrientation)
            }
            if (forceSync || desiredBars != lastAppliedBars) {
                lastAppliedBars = desiredBars
                window.applySystemBars(desiredBars)
            }
        }
        publishState()
    }

    private fun syncSensors() {
        val s = sensor ?: return
        val video = scene as? WindowScene.Video
        val shouldObserveLock = resumed && !destroyed && !env.inPip && !env.inMultiWindow &&
            video != null && video.autoRotate
        if (shouldObserveLock && !lockObserverActive) {
            lockObserverActive = true
            s.startLockObserver(::onSystemRotationLockChanged)
        } else if (!shouldObserveLock && lockObserverActive) {
            lockObserverActive = false
            s.stopLockObserver()
        }

        val shouldTrackAngles = shouldObserveLock && !video.storyMode && !systemRotationLocked
        if (shouldTrackAngles && !angleSensorActive) {
            angleSensorActive = true
            debouncer.syncInitialQuadrant(env.isLandscapeConfig)
            s.startAngleSensor(::onSensorAngle)
            logger?.log("ROTDBG", "orientation listener enabled")
        } else if (!shouldTrackAngles && angleSensorActive) {
            angleSensorActive = false
            debouncer.resetPending()
            s.stopAngleSensor()
        }
    }

    private fun stopSensors() {
        val s = sensor ?: return
        if (angleSensorActive) {
            angleSensorActive = false
            s.stopAngleSensor()
        }
        if (lockObserverActive) {
            lockObserverActive = false
            s.stopLockObserver()
        }
    }

    private fun onSystemRotationLockChanged(locked: Boolean) {
        if (destroyed) return
        systemRotationLocked = locked
        reconcile()
    }

    private fun onSensorAngle(degrees: Int) {
        if (destroyed || !resumed || env.inPip || env.inMultiWindow) return
        val video = scene as? WindowScene.Video ?: return
        val portraitFs = resolveVideoPortraitFullscreen(video)
        val orientationLocked = videoFullscreen && (fullscreenLocked || portraitFs)
        val action = debouncer.onAngle(
            degrees = degrees,
            fullscreen = videoFullscreen,
            smallestWidthDp = env.smallestWidthDp,
            autoRotateAllowed = video.autoRotate && !systemRotationLocked,
            orientationLocked = orientationLocked,
            portraitVideo = video.portraitVideo,
            portraitVideoFullscreenPortrait = video.portraitVideoFullscreenPortrait,
        ) ?: return
        when (action) {
            VideoPoseAction.EnterPortraitFullscreen -> {
                logger?.log("ROTDBG", "enter portrait fullscreen directly (angle=$degrees)")
                pendingRotation = null
                videoFullscreen = true
            }
            VideoPoseAction.RequestLandscape -> {
                pendingRotation = PendingRotation(toLandscape = true, sinceMs = clock())
                logger?.log("ROTDBG", "apply requestedOrientation=SensorLandscape (angle=$degrees)")
            }
            VideoPoseAction.RequestPortrait -> {
                pendingRotation = PendingRotation(toLandscape = false, sinceMs = clock())
                logger?.log("ROTDBG", "apply requestedOrientation=Portrait (angle=$degrees)")
            }
        }
        reconcile()
    }

    private fun resolveDesiredOrientation(): ScreenOrientation? = when (val current = scene) {
        is WindowScene.Video -> {
            val (orientation, updatedPending) = resolveVideoOrientationSpec(
                current, env, videoFullscreen, fullscreenLocked, pendingRotation, clock(),
            )
            pendingRotation = updatedPending
            orientation
        }
        is WindowScene.Live -> {
            if (current.portraitStream || isLiveWideSplit(current, env)) {
                liveManualLandscape = false
                if (current.portraitStream) wideFullscreen = false
            } else {
                wideFullscreen = false
            }
            resolveLiveOrientationSpec(current, env, liveManualLandscape)
        }
        is WindowScene.Local -> null
    }

    private fun publishState() {
        mutableState.value = when (val current = scene) {
            is WindowScene.Video -> {
                val portraitFs = resolveVideoPortraitFullscreen(current)
                PlaybackWindowState(
                    fullscreen = videoFullscreen,
                    fullscreenLocked = fullscreenLocked,
                    orientationLocked = videoFullscreen && (fullscreenLocked || portraitFs),
                    portraitFullscreen = portraitFs,
                    appliedOrientation = lastAppliedOrientation,
                    systemBars = lastAppliedBars,
                    sensorTracking = angleSensorActive,
                    backHandlesWindowExit = videoFullscreen && !current.storyMode,
                )
            }
            is WindowScene.Live -> {
                val wideSplit = isLiveWideSplit(current, env)
                if (!wideSplit) wideFullscreen = false
                val envLandscape = isLiveEnvLandscape(env)
                PlaybackWindowState(
                    fullscreen = (wideSplit && wideFullscreen) || (!current.portraitStream && envLandscape && !wideSplit),
                    orientationLocked = current.portraitStream,
                    wideSplit = wideSplit,
                    wideFullscreen = wideFullscreen,
                    appliedOrientation = lastAppliedOrientation,
                    systemBars = lastAppliedBars,
                    sensorTracking = false,
                    backHandlesWindowExit = !env.inPip && (
                        (wideSplit && wideFullscreen) ||
                            (env.isLandscapeConfig && !isTabletDevice(env.smallestWidthDp))
                        ),
                )
            }
            is WindowScene.Local -> PlaybackWindowState(
                fullscreen = true,
                appliedOrientation = lastAppliedOrientation,
                systemBars = lastAppliedBars,
                sensorTracking = false,
                backHandlesWindowExit = false,
            )
        }
    }
}
