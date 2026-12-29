package com.aritxonly.bdfun.design

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Window
import android.view.WindowManager

/** Android 传统亮度设置中 0 是关屏，1..255 对应窗口亮度 0..1。 */
internal fun legacyWindowBrightness(raw: Int): Float =
    ((raw - 1f) / 254f).coerceIn(0f, 1f)

/** 读取当前窗口亮度；手势开始时读取一次，避免系统滑块感知百分比与原始值混用。 */
fun currentWindowBrightness(activity: Activity?): Float {
    val window = activity?.window ?: return 0.5f
    val explicit = window.attributes.screenBrightness
    if (explicit in 0f..1f) return explicit
    if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2) {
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

/** 更新窗口亮度覆盖；手势尚未拖动时不写入，避免轻触抢占系统自动亮度。 */
fun applyWindowBrightness(activity: Activity?, value: Float, displacement: Float) {
    if (activity == null || activity.isDestroyed || activity.isFinishing ||
        !activity.hasWindowFocus() || activity.isInPictureInPictureMode || !value.isFinite()) return
    val window = activity.window
    val params = window.attributes
    if (displacement == 0f && params.screenBrightness < 0f) return
    val next = value.coerceIn(0f, 1f)
    if (params.screenBrightness == next) return
    params.screenBrightness = next
    window.attributes = params
}

/** 释放窗口亮度覆盖，交回系统自动亮度控制。 */
fun Window.releaseWindowBrightness() {
    val params = attributes
    if (params.screenBrightness < 0f) return
    params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    attributes = params
}
