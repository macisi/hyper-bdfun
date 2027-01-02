package com.aritxonly.bdfun

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.aritxonly.bdfun.core.application.PlaybackWindowCoordinator
import com.aritxonly.bdfun.core.application.WindowDisplayCoordinator
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.playback.AndroidPlaybackWindowAdapter
import com.aritxonly.bdfun.ui.AndroidWindowDisplayAdapter
import com.aritxonly.bdfun.ui.createWindowDisplayCoordinator
import kotlinx.coroutines.launch

/**
 * 所有应用内 Activity 的公共外壳。
 *
 * 紧凑窗口默认锁竖屏。折叠内屏半展开或完全展开时交由系统管理朝向；
 * 系统没有提供折叠姿态时，沿用最小宽度的平板判定。
 *
 * 使用 [PlaybackWindowCoordinator] 的播放宿主由基类统一转发生命周期与窗口变化，
 * 非播放宿主仅使用此处的空闲朝向默认值。
 */
abstract class BdFunActivity : ComponentActivity() {
    protected open val usesPlaybackWindow: Boolean get() = false
    internal open val playbackWindow: PlaybackWindowCoordinator? get() = null
    protected open val managesEdgeToEdge: Boolean = false
    private var foldPosture: FoldingFeature.State? = null
    private var displayCoordinatorInitialized = false
    internal val hasFoldPosture: Boolean get() = foldPosture != null
    internal var activitySlide: ActivitySlide? = null
        private set
    internal val playbackWindowAdapter by lazy { AndroidPlaybackWindowAdapter(this) }
    private val windowDisplayAdapter by lazy {
        AndroidWindowDisplayAdapter(window) { !isFinishing && !isDestroyed }
    }
    internal val windowDisplayCoordinator: WindowDisplayCoordinator by lazy {
        displayCoordinatorInitialized = true
        createWindowDisplayCoordinator(windowDisplayAdapter)
    }

    override fun startActivity(intent: Intent) = startActivity(intent, null)

    override fun startActivity(intent: Intent, options: Bundle?) {
        if (options != null || !launchSlide(intent, ::launchNow)) super.startActivity(intent, options)
    }

    @Suppress("DEPRECATION")
    private fun launchNow(intent: Intent, slide: Boolean) {
        super.startActivity(intent, null)
        if (slide) overridePendingTransition(0, 0)
    }

    override fun finish() {
        if (activitySlide?.close(::finishSlide) != true) super.finish()
    }

    @Suppress("DEPRECATION")
    private fun finishSlide() {
        super.finish()
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 所有应用内 Activity 的依赖初始化只在这里发生；系统服务/组件仍各自 ensure。
        AppGraph.ensure(applicationContext)
        if (savedInstanceState == null) {
            activitySlide = ActivitySlide.consume(this)?.also { slide ->
                // 最先注册，内容中的搜索、弹层和二级导航优先获得返回事件。
                val handler = com.aritxonly.bdfun.ui.FingerBackCallback(
                    { window.decorView.width }, slide::preview, slide::cancelPreview, ::finish,
                )
                handler.isBackEnabled = true
                navigationEventDispatcher.addHandler(handler)
                slide.open(onFailed = { handler.isBackEnabled = false })
            }
        }
        if (!managesEdgeToEdge) applyHyperEdgeToEdge()
        if (!usesPlaybackWindow) applyIdleOrientation()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@BdFunActivity)
                    .windowLayoutInfo(this@BdFunActivity).collect { layout ->
                        val posture = layout.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()?.state
                        if (posture != foldPosture) {
                            foldPosture = posture
                            onFoldPostureChanged()
                        }
                    }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        playbackWindow?.onResume()
    }

    override fun onPause() {
        playbackWindow?.onPause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        playbackWindow?.onWindowFocusChanged(hasFocus)
        if (displayCoordinatorInitialized) windowDisplayCoordinator.onWindowFocusChanged(hasFocus)
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent?): Boolean {
        if (displayCoordinatorInitialized && ev != null) {
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN,
                android.view.MotionEvent.ACTION_MOVE,
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_POINTER_DOWN -> windowDisplayCoordinator.recordWindowTouch()
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!managesEdgeToEdge) applyHyperEdgeToEdge(config = newConfig)
        notifyWindowDisplayEnvironmentChanged(newConfig)
        playbackWindow?.onEnvironmentChanged(playbackWindowAdapter.readEnvironment(newConfig))
            ?: if (!usesPlaybackWindow) applyIdleOrientation(newConfig) else Unit
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        notifyWindowDisplayEnvironmentChanged(newConfig)
        playbackWindow?.onEnvironmentChanged(
            playbackWindowAdapter.readEnvironment(newConfig, inMultiWindow = isInMultiWindowMode),
        )
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        notifyWindowDisplayEnvironmentChanged(newConfig, inPip = isInPictureInPictureMode)
        playbackWindow?.onEnvironmentChanged(
            playbackWindowAdapter.readEnvironment(newConfig, inPip = isInPictureInPictureMode),
        )
    }

    override fun onDestroy() {
        activitySlide?.dispose()
        activitySlide = null
        if (displayCoordinatorInitialized) windowDisplayCoordinator.onDestroy()
        playbackWindow?.onDestroy()
        super.onDestroy()
    }

    internal fun usesAppDarkTheme(config: Configuration = resources.configuration): Boolean {
        val setting = runCatching {
            AppGraph.settings.darkMode
        }.getOrNull()
        return when (setting) {
            1 -> false
            2 -> true
            else -> (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    internal fun applyHyperEdgeToEdge(
        darkStatusBar: Boolean? = null,
        darkNavigationBar: Boolean? = null,
        config: Configuration = resources.configuration,
    ) {
        val darkTheme = usesAppDarkTheme(config)
        val statusDark = darkStatusBar ?: darkTheme
        val navDark = darkNavigationBar ?: darkTheme
        enableEdgeToEdge(
            statusBarStyle = if (statusDark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
            navigationBarStyle = if (navDark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
        )
        window.isNavigationBarContrastEnforced = false
    }

    private fun notifyWindowDisplayEnvironmentChanged(
        config: Configuration = resources.configuration,
        inPip: Boolean = isInPictureInPictureMode,
    ) {
        if (!displayCoordinatorInitialized) return
        windowDisplayCoordinator.onEnvironmentChanged(windowDisplayAdapter.readEnvironment(config, inPip = inPip))
    }

    protected open fun onFoldPostureChanged() {
        notifyWindowDisplayEnvironmentChanged()
        playbackWindow?.onEnvironmentChanged(playbackWindowAdapter.readEnvironment())
            ?: if (!usesPlaybackWindow) applyIdleOrientation() else Unit
    }

    protected fun applyIdleOrientation(config: Configuration = resources.configuration) {
        val smallestWidthDp = config.smallestScreenWidthDp
        if (smallestWidthDp <= 0) return
        val allowRotation = foldPosture != null || isTabletDevice(smallestWidthDp)
        val orientation = if (allowRotation) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        if (requestedOrientation != orientation) {
            requestedOrientation = orientation
        }
    }
}
