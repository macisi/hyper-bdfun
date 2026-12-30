package com.aritxonly.bdfun

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.AppVersion
import com.aritxonly.bdfun.core.domain.update.UpdateEvaluation
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.bdfun.core.domain.update.evaluateUpdate
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.infra.bili.update.GithubUpdateRepository
import com.aritxonly.bdfun.navigation.createRouteIntent
import kotlinx.coroutines.launch

private const val UPDATE_CHECK_COOLDOWN_MS = 14_400_000L

/**
 * 冷启动最多每 4 小时检查一次：
 * - 开启「启动时自动检查更新」时，普通更新弹提示、强制更新直接进入锁定升级页；
 * - 关闭后不再弹普通更新提示，但仍静默校验强制更新策略，命中底线时照常拦截升级。
 */
internal fun ComponentActivity.checkUpdateOnStartup(
    onOptionalUpdate: (UpdateRelease) -> Unit,
    onForcedUpdate: (UpdateEvaluation) -> Unit,
) {
    if (BuildConfig.DEBUG) return
    val prefs = getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    val cachedForce = UpdateEnforcementStore.readActive(this)
    if (cachedForce == null && System.currentTimeMillis() - prefs.getLong("last_check", 0) < UPDATE_CHECK_COOLDOWN_MS) {
        return
    }
    val autoCheck = AppGraph.settings.autoCheckUpdate
    lifecycleScope.launch {
        val result = GithubUpdateRepository().catalog()
        if (result !is Outcome.Success) return@launch
        prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
        val current = AppVersion(BuildConfig.VERSION_NAME.removeSuffix("-debug"), BuildConfig.VERSION_CODE)
        val evaluation = evaluateUpdate(result.value, current)
        if (evaluation.forced && evaluation.minSupportedVersion != null) {
            UpdateEnforcementStore.persist(
                context = this@checkUpdateOnStartup,
                minVersionCode = evaluation.minSupportedVersion!!.code,
                minVersionName = evaluation.minSupportedVersion!!.name,
                message = evaluation.forceMessage,
            )
            if (!isFinishing && !isDestroyed) onForcedUpdate(evaluation)
            return@launch
        }
        UpdateEnforcementStore.clear(this@checkUpdateOnStartup)
        val release = evaluation.release ?: return@launch
        if (autoCheck && !isFinishing && !isDestroyed) {
            onOptionalUpdate(release)
        }
    }
}

internal fun Context.openForcedUpdatePage(message: String) {
    startActivity(
        createRouteIntent(this, Route.Update(forced = true, forceMessage = message))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )
}
