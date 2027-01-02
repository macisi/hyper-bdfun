package com.aritxonly.bdfun

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.aritxonly.bdfun.core.application.PlaybackSessionState
import com.aritxonly.bdfun.core.domain.AppIconVariant
import com.aritxonly.bdfun.data.LogCollector
import java.util.concurrent.Executors

internal const val LauncherAliasBlue = "com.aritxonly.bdfun.MainActivityLauncherBlue"
internal const val LauncherAliasPink = "com.aritxonly.bdfun.MainActivityLauncherPink"

internal data class ComponentStateChange(
    val className: String,
    val enabled: Boolean,
)

private fun AppIconVariant.aliasClassName(): String = when (this) {
    AppIconVariant.HyperBlue -> LauncherAliasBlue
    AppIconVariant.BiliPink -> LauncherAliasPink
}

/** 仅在实际播放或缓冲起播时阻止切图标；暂停挂载或已播完的会话不拦截。 */
internal fun isPlaybackBlockingIconSync(state: PlaybackSessionState): Boolean =
    state.active && (state.playback.playing || (state.playback.playWhenReady && !state.playback.ended))

/** 协调退后台切图标与后台播放结束后补同步；回到前台即取消待补任务。 */
internal class AppIconSyncCoordinator(private val onSync: () -> Unit) {
    private var startedActivities = 0
    private var pendingDeferredSync = false

    fun onActivityStarted() {
        startedActivities += 1
        pendingDeferredSync = false
    }

    fun onActivityStopped(isChangingConfigurations: Boolean, playbackBusy: Boolean) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        if (startedActivities != 0 || isChangingConfigurations) return
        if (playbackBusy) {
            pendingDeferredSync = true
            return
        }
        pendingDeferredSync = false
        onSync()
    }

    fun onPlaybackBusyChanged(playbackBusy: Boolean) {
        if (!playbackBusy && pendingDeferredSync && startedActivities == 0) {
            pendingDeferredSync = false
            onSync()
        }
    }
}

/** 先启用目标别名再停用旧别名，避免切换瞬间系统判定应用无可用桌面入口。 */
internal fun planAppIconComponentUpdates(
    target: AppIconVariant,
    blueEnabled: Boolean,
    pinkEnabled: Boolean,
): List<ComponentStateChange> {
    val enabledByAlias = mapOf(
        LauncherAliasBlue to blueEnabled,
        LauncherAliasPink to pinkEnabled,
    )
    val targetAlias = target.aliasClassName()
    val changes = ArrayList<ComponentStateChange>(enabledByAlias.size)
    if (enabledByAlias[targetAlias] != true) {
        changes += ComponentStateChange(targetAlias, enabled = true)
    }
    for ((alias, currentlyEnabled) in enabledByAlias) {
        if (alias != targetAlias && currentlyEnabled) {
            changes += ComponentStateChange(alias, enabled = false)
        }
    }
    return changes
}

private val iconSyncExecutor = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "app-icon-sync").apply { isDaemon = true }
}

internal fun syncAppIconAsync(context: Context, target: AppIconVariant) {
    val appContext = context.applicationContext
    iconSyncExecutor.execute { syncAppIcon(appContext, target) }
}

internal fun syncAppIcon(context: Context, target: AppIconVariant) {
    val pm = context.packageManager
    val pkg = context.packageName
    val blueComponent = ComponentName(pkg, LauncherAliasBlue)
    val pinkComponent = ComponentName(pkg, LauncherAliasPink)
    val blueEnabled = isComponentEnabled(pm, blueComponent, defaultEnabled = true)
    val pinkEnabled = isComponentEnabled(pm, pinkComponent, defaultEnabled = false)
    val updates = planAppIconComponentUpdates(target, blueEnabled = blueEnabled, pinkEnabled = pinkEnabled)
    if (updates.isEmpty()) return
    for (change in updates) {
        val state = if (change.enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        try {
            pm.setComponentEnabledSetting(ComponentName(pkg, change.className), state, PackageManager.DONT_KILL_APP)
        } catch (error: Throwable) {
            LogCollector.record(
                "AppIconSwitcher",
                "setComponentEnabledSetting failed (${change.className}): ${error.javaClass.simpleName}: ${error.message}",
            )
        }
    }
}

private fun isComponentEnabled(pm: PackageManager, component: ComponentName, defaultEnabled: Boolean): Boolean =
    when (pm.getComponentEnabledSetting(component)) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
        else -> defaultEnabled
    }
