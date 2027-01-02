package com.aritxonly.teakui.chrome

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** 当应用内关闭动效或系统动画时长缩放 <= 0 / 非有限数时，进入低动态降级态。 */
fun isReducedMotion(animationsEnabled: Boolean, animatorDurationScale: Float): Boolean =
    !animationsEnabled || !animatorDurationScale.isFinite() || animatorDurationScale <= 0f

/** 双轨动效总开关解析结果。 */
fun resolveMotionEnabled(animationsEnabled: Boolean, animatorDurationScale: Float): Boolean =
    !isReducedMotion(animationsEnabled, animatorDurationScale)

/** 全局动效开关：关闭后所有手写补间/弹簧直接落到目标值。 */
object TeakMotion {
    @Volatile
    var enabled: Boolean = true

    @Volatile
    internal var systemDurationScale: Float = 1f

    fun sync(animationsEnabled: Boolean, animatorDurationScale: Float = systemDurationScale) {
        systemDurationScale = animatorDurationScale
        enabled = resolveMotionEnabled(animationsEnabled, animatorDurationScale)
    }
}

/** 宿主通过此 CompositionLocal 向 TeakContentTheme 注入应用内动效开关，避免膨胀主题参数列表。 */
val LocalAppAnimationsEnabled = staticCompositionLocalOf { true }

/** 双轨低动态降级状态：同时响应应用内设置与系统 ANIMATOR_DURATION_SCALE。 */
val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
fun rememberSystemAnimatorDurationScale(): Float {
    val resolver = LocalContext.current.contentResolver
    var scale by remember(resolver) { mutableFloatStateOf(readSystemAnimatorDurationScale(resolver)) }
    DisposableEffect(resolver) {
        scale = readSystemAnimatorDurationScale(resolver)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scale = readSystemAnimatorDurationScale(resolver)
            }
        }
        val registered = runCatching {
            val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
            if (uri != null) {
                resolver.registerContentObserver(uri, false, observer)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        onDispose {
            if (registered) {
                runCatching { resolver.unregisterContentObserver(observer) }
            }
        }
    }
    return scale
}

private fun readSystemAnimatorDurationScale(resolver: ContentResolver): Float =
    runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
