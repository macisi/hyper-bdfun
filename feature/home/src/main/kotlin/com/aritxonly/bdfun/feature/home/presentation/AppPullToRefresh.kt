package com.aritxonly.bdfun.feature.home.presentation

import android.os.VibrationEffect
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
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
import com.aritxonly.teakui.chrome.TeakLoadingLabelStyle
import com.aritxonly.teakui.theme.LocalHapticsEnabled
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.RefreshState
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val AppRefreshTexts = listOf("下拉刷新", "松手刷新", "正在刷新...", "刷新成功")

private object NoOpHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@Composable
fun AppPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    refreshTexts: List<String> = AppRefreshTexts,
    onRefreshActiveChange: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val pullState = rememberPullToRefreshState()
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled by rememberUpdatedState(LocalHapticsEnabled.current)
    val latestOnRefreshActiveChange by rememberUpdatedState(onRefreshActiveChange)
    val outerHapticFeedback = LocalHapticFeedback.current
    LaunchedEffect(pullState) {
        snapshotFlow { pullState.refreshState != RefreshState.Idle }
            .distinctUntilChanged()
            .collect { active -> latestOnRefreshActiveChange?.invoke(active) }
    }
    LaunchedEffect(pullState, context, view) {
        snapshotFlow { pullState.refreshState }
            .distinctUntilChanged()
            .collect { state ->
                if (state == RefreshState.ThresholdReached && hapticsEnabled) {
                    val steps = HapticWaveformPolicy.stepsFor(HapticCue.PULL_REFRESH_THRESHOLD).map { step ->
                        HyperPrimitiveStep(step.primitive.toCompositionId(), step.scale, step.delayMs)
                    }
                    val fallback = HapticWaveformPolicy.fallbackOneShotFor(HapticCue.PULL_REFRESH_THRESHOLD)
                    val envelope = HapticEnvelopePolicy.envelopeFor(HapticCue.PULL_REFRESH_THRESHOLD)?.let { domain ->
                        val wave = HapticEnvelopePolicy.toAmplitudeWaveform(domain)
                        HyperEnvelopeSpec(
                            initialSharpness = domain.initialSharpness,
                            points = domain.points.map { HyperEnvelopePoint(it.intensity, it.sharpness, it.durationMs) },
                            waveformTimingsMs = wave.timingsMs,
                            waveformAmplitudes = wave.amplitudes,
                        )
                    }
                    HyperVibratorEngine.play(
                        context = context,
                        steps = steps,
                        fallbackDurationMs = fallback.durationMs,
                        fallbackAmplitude = fallback.amplitude,
                        fallbackView = view,
                        fallbackConstant = HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE,
                        envelope = envelope,
                        miHaptic = HyperMiHapticSpec(
                            heJson = MiHapticHePolicy.heJsonFor(HapticCue.PULL_REFRESH_THRESHOLD),
                            presetKey = MiHapticHePolicy.presetKeyFor(HapticCue.PULL_REFRESH_THRESHOLD),
                            fallbackPresetKey = MiHapticHePolicy.fallbackPresetKeyFor(HapticCue.PULL_REFRESH_THRESHOLD),
                        ),
                    )
                }
            }
    }
    CompositionLocalProvider(LocalHapticFeedback provides NoOpHapticFeedback) {
        PullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = modifier,
            pullToRefreshState = pullState,
            contentPadding = contentPadding,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            refreshTexts = refreshTexts,
            refreshTextStyle = TeakLoadingLabelStyle,
        ) {
            CompositionLocalProvider(LocalHapticFeedback provides outerHapticFeedback) {
                content()
            }
        }
    }
}

private fun HapticPrimitive.toCompositionId(): Int = when (this) {
    HapticPrimitive.TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
    HapticPrimitive.LOW_TICK -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
    HapticPrimitive.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
    HapticPrimitive.THUD -> VibrationEffect.Composition.PRIMITIVE_THUD
    HapticPrimitive.QUICK_RISE -> VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
}
