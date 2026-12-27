package com.aritxonly.bdfun.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import com.aritxonly.bdfun.core.domain.HapticCue
import com.aritxonly.bdfun.core.domain.HapticEnvelopePolicy
import com.aritxonly.bdfun.core.domain.HapticPrimitive
import com.aritxonly.bdfun.core.domain.HapticWaveformPolicy
import com.aritxonly.bdfun.core.domain.MiHapticHePolicy
import com.aritxonly.bdfun.design.HyperEnvelopePoint
import com.aritxonly.bdfun.design.HyperEnvelopeSpec
import com.aritxonly.bdfun.design.HyperMiHapticSpec
import com.aritxonly.bdfun.design.HyperPrimitiveStep
import com.aritxonly.bdfun.design.HyperVibratorEngine

/**
 * 视频页交互与进度条刻度线性马达反馈：
 * - 点赞 / 投币 / 收藏各自独立波形；
 * - 一键三连长按蓄力递增强度与节拍，完成瞬间 `QUICK_RISE` + `CLICK` + `THUD` 组合重击；
 * - 进度条常规拖动给予单次轻刻度；越过章节 / 空降助手边界改为更明显的双段确认。
 */
internal class VideoActionHaptics(
    private val context: Context,
    private val enabled: Boolean = true,
    private val view: View? = null,
) {
    fun defaultVibrator(): Vibrator? =
        if (!enabled) null else HyperVibratorEngine.defaultVibrator(context)

    fun tap() = play(HapticCue.TAP_LIGHT, HapticFeedbackConstants.KEYBOARD_TAP)

    fun switchToggle() = play(HapticCue.SWITCH_TOGGLE, HapticFeedbackConstants.CLOCK_TICK)

    fun like(positive: Boolean = true) =
        if (positive) play(HapticCue.LIKE, HapticFeedbackConstants.CONTEXT_CLICK) else tap()

    fun coin() = play(HapticCue.COIN, HapticFeedbackConstants.CONFIRM)

    fun favorite(positive: Boolean = true) =
        if (positive) play(HapticCue.FAVORITE, HapticFeedbackConstants.CONFIRM) else tap()

    fun seekTick() = play(HapticCue.SEEK_BOUNDARY_TICK, HapticFeedbackConstants.CLOCK_TICK)

    fun stepDetent() = play(HapticCue.STEP_DETENT, HapticFeedbackConstants.CLOCK_TICK)

    fun boundaryLimit() = play(HapticCue.BOUNDARY_LIMIT, HapticFeedbackConstants.GESTURE_END)

    fun holdConfirm() = play(HapticCue.HOLD_CONFIRM, HapticFeedbackConstants.LONG_PRESS)

    /** 按住三连蓄力期间递增节奏微震。 */
    fun pulseVibrate(chargeStage: Int = 0) =
        play(HapticCue.TRIPLE_CHARGE_PULSE, HapticFeedbackConstants.CLOCK_TICK, chargeStage)

    /** 三连触发完成瞬间：MiHaptic 连续上冲+峰值重击+余韵衰减（兜底 QUICK_RISE + CLICK + THUD）。 */
    fun strongVibrate() =
        play(HapticCue.TRIPLE_COMPLETE, HapticFeedbackConstants.LONG_PRESS, cancelExisting = true)

    private fun play(
        cue: HapticCue,
        fallbackConstant: Int,
        chargeStage: Int = 0,
        cancelExisting: Boolean = false,
    ) {
        if (!enabled) return
        val steps = HapticWaveformPolicy.stepsFor(cue, chargeStage).map { step ->
            HyperPrimitiveStep(step.primitive.toCompositionId(), step.scale, step.delayMs)
        }
        val fallback = HapticWaveformPolicy.fallbackOneShotFor(cue, chargeStage)
        HyperVibratorEngine.play(
            context = context,
            steps = steps,
            fallbackDurationMs = fallback.durationMs,
            fallbackAmplitude = fallback.amplitude,
            cancelExisting = cancelExisting,
            fallbackView = view,
            fallbackConstant = fallbackConstant,
            envelope = cue.toHyperEnvelope(chargeStage),
            miHaptic = HyperMiHapticSpec(
                heJson = MiHapticHePolicy.heJsonFor(cue, chargeStage),
                presetKey = MiHapticHePolicy.presetKeyFor(cue),
                fallbackPresetKey = MiHapticHePolicy.fallbackPresetKeyFor(cue),
            ),
        )
    }

    private fun HapticCue.toHyperEnvelope(chargeStage: Int): HyperEnvelopeSpec? {
        val domain = HapticEnvelopePolicy.envelopeFor(this, chargeStage) ?: return null
        val wave = HapticEnvelopePolicy.toAmplitudeWaveform(domain)
        return HyperEnvelopeSpec(
            initialSharpness = domain.initialSharpness,
            points = domain.points.map { HyperEnvelopePoint(it.intensity, it.sharpness, it.durationMs) },
            waveformTimingsMs = wave.timingsMs,
            waveformAmplitudes = wave.amplitudes,
        )
    }

    private fun HapticPrimitive.toCompositionId(): Int = when (this) {
        HapticPrimitive.TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
        HapticPrimitive.LOW_TICK -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        HapticPrimitive.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
        HapticPrimitive.THUD -> VibrationEffect.Composition.PRIMITIVE_THUD
        HapticPrimitive.QUICK_RISE -> VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
    }
}
