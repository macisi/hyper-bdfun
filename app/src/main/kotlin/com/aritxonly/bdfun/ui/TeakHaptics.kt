package com.aritxonly.bdfun.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.VibrationEffect
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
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
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.teakui.theme.LocalHapticsEnabled

/**
 * 小米 X 轴线性马达统一轻触与微震反馈。
 *
 * 全部波形受设置中的 `vibrationEnabled`（[LocalHapticsEnabled]）控制；
 * 关闭后所有调用均立即静默返回。
 */
internal class TeakHaptics(private val view: View, private val enabled: Boolean) {
    fun tap() = dispatch(HapticCue.TAP_LIGHT, HapticFeedbackConstants.KEYBOARD_TAP)

    fun tabSwitch() = dispatch(HapticCue.TAB_SWITCH, HapticFeedbackConstants.CLOCK_TICK)

    fun searchTap() = dispatch(HapticCue.SEARCH_INPUT, HapticFeedbackConstants.CLOCK_TICK)

    fun searchInput() = dispatch(HapticCue.SEARCH_INPUT, HapticFeedbackConstants.KEYBOARD_TAP)

    fun contextClick() = dispatch(HapticCue.TAP_LIGHT, HapticFeedbackConstants.CONTEXT_CLICK)

    fun switchToggle() = dispatch(HapticCue.SWITCH_TOGGLE, HapticFeedbackConstants.CLOCK_TICK)

    fun stepDetent() = dispatch(HapticCue.STEP_DETENT, HapticFeedbackConstants.CLOCK_TICK)

    fun boundaryLimit() = dispatch(HapticCue.BOUNDARY_LIMIT, HapticFeedbackConstants.GESTURE_END)

    fun holdConfirm() = dispatch(HapticCue.HOLD_CONFIRM, HapticFeedbackConstants.LONG_PRESS)

    fun longPress() = holdConfirm()

    fun like(positive: Boolean = true) =
        if (positive) dispatch(HapticCue.LIKE, HapticFeedbackConstants.CONTEXT_CLICK) else tap()

    fun coin() = dispatch(HapticCue.COIN, HapticFeedbackConstants.CONFIRM)

    fun favorite(positive: Boolean = true) =
        if (positive) dispatch(HapticCue.FAVORITE, HapticFeedbackConstants.CONFIRM) else tap()

    fun pullRefreshThreshold() =
        dispatch(HapticCue.PULL_REFRESH_THRESHOLD, HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE)

    fun seekTick() = dispatch(HapticCue.SEEK_BOUNDARY_TICK, HapticFeedbackConstants.CLOCK_TICK)

    private fun dispatch(cue: HapticCue, fallbackConstant: Int) {
        if (!enabled) return
        val steps = HapticWaveformPolicy.stepsFor(cue).map { step ->
            HyperPrimitiveStep(step.primitive.toCompositionId(), step.scale, step.delayMs)
        }
        val fallback = HapticWaveformPolicy.fallbackOneShotFor(cue)
        HyperVibratorEngine.play(
            context = view.context,
            steps = steps,
            fallbackDurationMs = fallback.durationMs,
            fallbackAmplitude = fallback.amplitude,
            fallbackView = view,
            fallbackConstant = fallbackConstant,
            envelope = cue.toHyperEnvelope(),
            miHaptic = cue.toMiHapticSpec(),
        )
    }
}

private fun HapticCue.toMiHapticSpec(): HyperMiHapticSpec = HyperMiHapticSpec(
    heJson = MiHapticHePolicy.heJsonFor(this),
    presetKey = MiHapticHePolicy.presetKeyFor(this),
    fallbackPresetKey = MiHapticHePolicy.fallbackPresetKeyFor(this),
)

private fun HapticCue.toHyperEnvelope(): HyperEnvelopeSpec? {
    val domain = HapticEnvelopePolicy.envelopeFor(this) ?: return null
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

@Composable
internal fun BindHapticIntensity(settings: SettingsBindings) {
    // 在组合期读取：SideEffect 内的状态读取不属于重组依赖，改档位后不会刷新引擎。
    val hapticIntensity = settings.hapticIntensity
    SideEffect { HyperVibratorEngine.setIntensityLevel(hapticIntensity) }
}

@Composable
internal fun rememberTeakHaptics(): TeakHaptics {
    val view = LocalView.current
    val enabled = LocalHapticsEnabled.current
    return remember(view, enabled) { TeakHaptics(view, enabled) }
}

/** 非 Composable 的路由入口（打开视频等）用：沿 ContextWrapper 找 Activity 的 decorView。 */
internal fun Context.teakTapHaptic() {
    if (!com.aritxonly.bdfun.AppGraph.settings.vibrationEnabled) return
    val steps = HapticWaveformPolicy.stepsFor(HapticCue.TAP_LIGHT).map { step ->
        HyperPrimitiveStep(step.primitive.toCompositionId(), step.scale, step.delayMs)
    }
    val fallback = HapticWaveformPolicy.fallbackOneShotFor(HapticCue.TAP_LIGHT)
    var current: Context? = this
    var decorView: View? = null
    while (current != null) {
        if (current is Activity) {
            decorView = current.window?.decorView
            break
        }
        current = (current as? ContextWrapper)?.baseContext
    }
    HyperVibratorEngine.play(
        context = this,
        steps = steps,
        fallbackDurationMs = fallback.durationMs,
        fallbackAmplitude = fallback.amplitude,
        fallbackView = decorView,
        fallbackConstant = HapticFeedbackConstants.KEYBOARD_TAP,
        miHaptic = HapticCue.TAP_LIGHT.toMiHapticSpec(),
    )
}
