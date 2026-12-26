package com.aritxonly.bdfun

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.bdfun.infra.bili.update.GithubUpdateRepository
import kotlinx.coroutines.launch

/** 冷启动最多每 4 小时检查一次；受「启动时自动检查更新」开关控制，失败不写检查时间。 */
internal fun ComponentActivity.checkUpdateOnStartup(onUpdate: (UpdateRelease) -> Unit) {
    if (BuildConfig.DEBUG) return
    if (!AppGraph.settings.autoCheckUpdate) return
    val prefs = getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    if (System.currentTimeMillis() - prefs.getLong("last_check", 0) < 14_400_000L) return
    lifecycleScope.launch {
        val result = GithubUpdateRepository().latest(BuildConfig.VERSION_NAME.startsWith("preview-"))
        if (result is Outcome.Success) {
            prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
            val release = result.value ?: return@launch
            if (release.version.code > BuildConfig.VERSION_CODE && !isFinishing && !isDestroyed) {
                onUpdate(release)
            }
        }
    }
}
