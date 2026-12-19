package com.aritxonly.bdfun.design

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import java.util.concurrent.ConcurrentHashMap

data class HyperPrimitiveStep(
    val primitiveId: Int,
    val scale: Float,
    val delayMs: Int = 0,
)

/**
 * 小米 X 轴线性马达波形执行器：
 * 通过 [VibratorManager] + [VibrationEffect.Composition] 原语播放精细触感，
 * 按 [Vibrator.areAllPrimitivesSupported] 做能力检测并平滑回退到 OneShot / View 触感。
 */
object HyperVibratorEngine {
    private val supportCache = ConcurrentHashMap<List<Int>, Boolean>()

    fun defaultVibrator(context: Context): Vibrator? {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        return manager?.defaultVibrator?.takeIf { it.hasVibrator() }
    }

    fun clearCapabilityCache() {
        supportCache.clear()
    }

    fun play(
        context: Context,
        steps: List<HyperPrimitiveStep>,
        fallbackDurationMs: Long,
        fallbackAmplitude: Int,
        cancelExisting: Boolean = false,
        fallbackView: View? = null,
        fallbackConstant: Int = HapticFeedbackConstants.CLOCK_TICK,
    ) {
        val vibrator = defaultVibrator(context)
        if (vibrator == null) {
            fallbackView?.performHapticFeedback(fallbackConstant)
            return
        }
        if (cancelExisting) {
            runCatching { vibrator.cancel() }
        }
        if (steps.isNotEmpty() && supportsAll(vibrator, steps)) {
            val composed = runCatching {
                val builder = VibrationEffect.startComposition()
                for (step in steps) {
                    builder.addPrimitive(
                        step.primitiveId,
                        step.scale.coerceIn(0f, 1f),
                        step.delayMs.coerceAtLeast(0),
                    )
                }
                builder.compose()
            }.getOrNull()
            if (composed != null && runCatching { vibrator.vibrate(composed) }.isSuccess) {
                return
            }
        }
        val amp = if (vibrator.hasAmplitudeControl()) {
            fallbackAmplitude.coerceIn(1, 255)
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }
        val oneShot = runCatching {
            VibrationEffect.createOneShot(fallbackDurationMs.coerceAtLeast(1L), amp)
        }.getOrNull()
        if (oneShot != null && runCatching { vibrator.vibrate(oneShot) }.isSuccess) {
            return
        }
        fallbackView?.performHapticFeedback(fallbackConstant)
    }

    private fun supportsAll(vibrator: Vibrator, steps: List<HyperPrimitiveStep>): Boolean {
        val key = steps.map { it.primitiveId }.distinct().sorted()
        return supportCache.getOrPut(key) {
            runCatching {
                vibrator.areAllPrimitivesSupported(*key.toIntArray())
            }.getOrDefault(false)
        }
    }
}
