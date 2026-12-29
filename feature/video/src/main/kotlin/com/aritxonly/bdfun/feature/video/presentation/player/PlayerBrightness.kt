package com.aritxonly.bdfun.ui

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings

/** Android 传统亮度设置中 0 是关屏，1..255 对应窗口亮度 0..1。 */
internal fun legacyWindowBrightness(raw: Int): Float =
    ((raw - 1f) / 254f).coerceIn(0f, 1f)

fun currentBrightness(activity: Activity?): Float {
    val window = activity?.window ?: return 0.5f
    val explicit = window.attributes.screenBrightness
    if (explicit in 0f..1f) return explicit
    // 只在手势开始时读一次。系统滑块的感知百分比不能直接作为窗口的原始值。
    if (Build.VERSION.SDK_INT >= 37 && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2) {
        val display = window.decorView.display
        if (display != null) {
            val raw = runCatching {
                activity.getSystemService(DisplayManager::class.java)
                    ?.getBrightness(display.displayId, DisplayManager.BRIGHTNESS_UNIT_RAW)
            }.getOrNull()
            if (raw != null && raw in 0f..1f) return raw
        }
    }
    val level = Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    return legacyWindowBrightness(level)
}

fun applyBrightness(activity: Activity?, value: Float, displacement: Float) {
    if (activity == null || activity.isDestroyed || activity.isFinishing ||
        !activity.hasWindowFocus() || activity.isInPictureInPictureMode || !value.isFinite()) return
    val window = activity.window
    val params = window.attributes
    // 手势还没开始覆盖窗口亮度时不写，避免一次触摸就抢占系统自动亮度。
    if (displacement == 0f && params.screenBrightness < 0f) return
    val next = value.coerceIn(0f, 1f)
    if (params.screenBrightness == next) return
    params.screenBrightness = next
    window.attributes = params
}
