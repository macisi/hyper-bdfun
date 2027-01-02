package com.aritxonly.bdfun

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Bundle
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.data.SettingsStore
import com.aritxonly.bdfun.data.registerProcessMemoryBudgetGuard
import com.aritxonly.bdfun.di.trimAppImageMemory
import com.aritxonly.bdfun.infra.bili.trimBiliMemoryCaches
import com.aritxonly.bdfun.infra.bili.warmupBiliNetworkAsync
import com.aritxonly.bdfun.infra.playback.HyperMediaPreloadManager
import com.aritxonly.bdfun.infra.playback.restoreStrategyLoadControlMemory
import com.aritxonly.bdfun.infra.playback.trimStrategyLoadControlMemory
import com.aritxonly.bdfun.ui.BdFunTheme

/**
 * 进程级生命周期入口：
 * - 启动时异步热身 B 站核心域名 DNS（不阻塞主线程）；
 * - 响应 Android 17 内存上限 & HyperOS 4 后台留存内存精算，统一收紧图片/弹幕位图、
 *   播放器非活跃预加载缓冲与分段弹幕缓存；回到前台时恢复播放器缓冲预算。
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        LogCollector.init(applicationContext)
        warmupBiliNetworkAsync()
        com.aritxonly.bdfun.widget.publishWidgetPreviewsAsync(this)
        registerProcessMemoryBudgetGuard(this) {
            @Suppress("DEPRECATION")
            val trimLevel = ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
            dispatchAppTrimMemory(
                level = trimLevel,
                onTrimImage = { trimAppImageMemory(this, it) },
            )
        }
        val iconSync = AppIconSyncCoordinator {
            AppGraph.currentAppIconVariantOrNull()?.let { syncAppIconAsync(applicationContext, it) }
        }
        var playbackObserverAttached = false
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = iconSync.onActivityStarted()
            override fun onActivityResumed(activity: Activity) = restoreStrategyLoadControlMemory()
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) {
                val playbackBusy = AppGraph.isPlaybackBlockingIconSync()
                iconSync.onActivityStopped(
                    isChangingConfigurations = activity.isChangingConfigurations,
                    playbackBusy = playbackBusy,
                )
                if (playbackBusy && !playbackObserverAttached) {
                    playbackObserverAttached = AppGraph.observePlaybackBlockingIconSync { busy ->
                        iconSync.onPlaybackBusyChanged(busy)
                    }
                }
            }
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        dispatchAppTrimMemory(
            level = level,
            onTrimImage = { trimAppImageMemory(this, it) },
        )
    }
}

@Suppress("DEPRECATION")
internal fun shouldTrimAppMemory(level: Int): Boolean =
    level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW

internal fun dispatchAppTrimMemory(
    level: Int,
    onTrimImage: (Int) -> Unit,
    onTrimPlayerBuffer: (Int) -> Unit = ::trimStrategyLoadControlMemory,
    onTrimBiliCaches: (Int) -> Unit = ::trimBiliMemoryCaches,
    onTrimPreload: (Int) -> Unit = HyperMediaPreloadManager::trimMemory,
) {
    if (!shouldTrimAppMemory(level)) return
    onTrimImage(level)
    onTrimPlayerBuffer(level)
    onTrimBiliCaches(level)
    onTrimPreload(level)
}

internal val BdFunContainerRadius = 16.dp

@Composable
fun BdFunApp(settings: SettingsStore, overlay: @Composable () -> Unit = {}) {
    com.aritxonly.bdfun.ui.PageChromeScope {
        val theme = rememberMainShellTheme(settings)
        com.aritxonly.bdfun.ui.BindHapticIntensity(settings)
        BdFunTheme(
            dark = theme.dark,
            lightColors = theme.light,
            darkColors = theme.darkColors,
            materialColors = theme.materialColors,
            blurEnabled = settings.blurEnabled,
            refractionEnabled = settings.refractionEnabled,
            fontScale = settings.fontScale,
            hapticsEnabled = settings.vibrationEnabled,
            predictiveBackEnabled = settings.predictiveBackEnabled,
            colorStyle = settings.colorStyle,
            animationsEnabled = settings.animationsEnabled,
        ) {
            com.aritxonly.bdfun.ui.WithOfficialMiuixGlass {
                val background = androidx.compose.material3.MaterialTheme.colorScheme.background
                val shell = rememberMainShellState(background)
                CompositionLocalProvider(LocalTeakBackdrop provides shell.backdrops.main,
                    com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings provides settings,
                    com.aritxonly.bdfun.ui.LocalRichTextDependencies provides AppGraph.richTextDependencies,
                    com.aritxonly.bdfun.ui.LocalCollectionDependencies provides AppGraph.collectionDependencies) {
                    MainShellEffects(shell)
                    MainScaffold(settings, shell, theme.dark, background)
                    // 全局形变菜单宿主：在 LocalTeakBackdrop（主壳玻璃底片）作用域内，
                    // 但和 MainScaffold 平级，不会被主壳自己的录制层包含。
                    overlay()
                }
            }
        }
    }
}
