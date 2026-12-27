package com.aritxonly.bdfun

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
import com.aritxonly.bdfun.core.domain.isTabletDevice
import kotlinx.coroutines.launch

/**
 * 所有应用内 Activity 的公共外壳。
 *
 * 紧凑窗口默认锁竖屏。折叠内屏半展开或完全展开时交由系统管理朝向；
 * 系统没有提供折叠姿态时，沿用最小宽度的平板判定。
 *
 * 视频页在全屏时由播放器自己写横屏朝向，全屏退出后再回到这里定义的 idle 朝向，
 * 所以基类只负责“非全屏”的默认值。
 */
abstract class BdFunActivity : ComponentActivity() {
    protected open val managesOrientationOnConfigurationChange: Boolean = false
    protected open val managesEdgeToEdge: Boolean = false
    private var foldPosture: FoldingFeature.State? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 所有应用内 Activity 的依赖初始化只在这里发生；系统服务/组件仍各自 ensure。
        AppGraph.ensure(applicationContext)
        if (!managesEdgeToEdge) applyHyperEdgeToEdge()
        applyIdleOrientation()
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

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!managesEdgeToEdge) applyHyperEdgeToEdge(config = newConfig)
        if (!managesOrientationOnConfigurationChange) applyIdleOrientation(newConfig)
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

    protected open fun onFoldPostureChanged() {
        if (!managesOrientationOnConfigurationChange) applyIdleOrientation()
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
