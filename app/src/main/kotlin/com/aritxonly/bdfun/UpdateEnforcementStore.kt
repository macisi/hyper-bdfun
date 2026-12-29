package com.aritxonly.bdfun

import android.content.Context
import com.aritxonly.bdfun.core.domain.update.DEFAULT_FORCE_UPDATE_MESSAGE

internal data class CachedForceUpdate(
    val minVersionCode: Int,
    val minVersionName: String,
    val message: String,
)

/**
 * 持久化当前命中的强制更新底线，防止旋转、重启、断网或切到竖屏入口绕过升级；
 * 一旦本地 BuildConfig.VERSION_CODE >= minVersionCode 自动清除。
 */
internal object UpdateEnforcementStore {
    private const val PREFS = "app_updates"
    private const val KEY_MIN_CODE = "forced_min_code"
    private const val KEY_MIN_NAME = "forced_min_name"
    private const val KEY_MESSAGE = "forced_message"

    fun readActive(context: Context, currentVersionCode: Int = BuildConfig.VERSION_CODE): CachedForceUpdate? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val minCode = prefs.getInt(KEY_MIN_CODE, -1)
        if (minCode <= 0) return null
        if (currentVersionCode >= minCode) {
            clear(context)
            return null
        }
        return CachedForceUpdate(
            minVersionCode = minCode,
            minVersionName = prefs.getString(KEY_MIN_NAME, "").orEmpty(),
            message = prefs.getString(KEY_MESSAGE, "").orEmpty().ifBlank { DEFAULT_FORCE_UPDATE_MESSAGE },
        )
    }

    fun persist(context: Context, minVersionCode: Int, minVersionName: String, message: String) {
        if (minVersionCode <= 0) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_MIN_CODE, minVersionCode)
            .putString(KEY_MIN_NAME, minVersionName)
            .putString(KEY_MESSAGE, message.trim().ifBlank { DEFAULT_FORCE_UPDATE_MESSAGE })
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_MIN_CODE)
            .remove(KEY_MIN_NAME)
            .remove(KEY_MESSAGE)
            .apply()
    }
}
