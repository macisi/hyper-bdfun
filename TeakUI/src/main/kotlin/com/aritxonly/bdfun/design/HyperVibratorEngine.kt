package com.aritxonly.bdfun.design

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.RequiresApi
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentMap

data class HyperPrimitiveStep(
    val primitiveId: Int,
    val scale: Float,
    val delayMs: Int = 0,
)

data class HyperEnvelopePoint(
    val intensity: Float,
    val sharpness: Float,
    val durationMs: Long,
)

class HyperEnvelopeSpec(
    val initialSharpness: Float,
    val points: List<HyperEnvelopePoint>,
    val waveformTimingsMs: LongArray = LongArray(0),
    val waveformAmplitudes: IntArray = IntArray(0),
)

private data class CachedEnvelopeCapabilities(
    val supported: Boolean,
    val maxControlPoints: Int,
    val minPointDurationMs: Long,
    val maxPointDurationMs: Long,
    val maxTotalDurationMs: Long,
)

private const val MAX_PORTABLE_ENVELOPE_POINTS = 16

/**
 * 小米 X 轴线性马达波形执行器（六档渐进）：
 * 0A. 澎湃 OS 4 原生 MiHaptic / RichTap 2.0 HE JSON（`android.os.HapticPlayer`，用于情感/三连高潮波形）；
 * 0B. 澎湃系统 HAL 预置线性马达库（`miui.util.HapticFeedbackUtil`，用于微触/齿轮刻度/边界）；
 * 1. API 36+ `BasicEnvelopeBuilder` PWLE 连续感知包络（硬件支持时）；
 * 2. `VibrationEffect.Composition` 原语组合；
 * 3. `AMPLITUDE_CONTROL` 连续多段 `createWaveform` 振幅包络；
 * 4. OneShot / View 触感兜底。
 */
object HyperVibratorEngine {
    private val supportCache: ConcurrentMap<List<Int>, Boolean> = ConcurrentHashMap()
    private val envelopeCapCache: ConcurrentMap<Int, CachedEnvelopeCapabilities> = ConcurrentHashMap()

    @Volatile var intensityLevel: Int = 1
        private set

    fun setIntensityLevel(level: Int) {
        intensityLevel = level.coerceIn(0, 2)
    }

    private fun intensityScale(): Float = when (intensityLevel) {
        0 -> 0.35f
        2 -> 1.7f
        else -> 1f
    }

    fun defaultVibrator(context: Context): Vibrator? {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        return manager?.defaultVibrator?.takeIf { it.hasVibrator() }
    }

    fun clearCapabilityCache() {
        supportCache.clear()
        envelopeCapCache.clear()
        HyperMiHapticBridge.clearCache()
    }

    fun play(
        context: Context,
        steps: List<HyperPrimitiveStep>,
        fallbackDurationMs: Long,
        fallbackAmplitude: Int,
        cancelExisting: Boolean = false,
        fallbackView: View? = null,
        fallbackConstant: Int = HapticFeedbackConstants.CLOCK_TICK,
        envelope: HyperEnvelopeSpec? = null,
        miHaptic: HyperMiHapticSpec? = null,
    ) {
        val vibrator = defaultVibrator(context)
        if (vibrator == null) {
            fallbackView?.performHapticFeedback(fallbackConstant)
            return
        }
        val level = intensityLevel
        val scale = intensityScale()
        val scaledEnvelope = envelope?.let { scaleEnvelope(it, scale) }
        val scaledSteps = if (scale == 1f) steps else steps.map { it.copy(scale = (it.scale * scale).coerceIn(0.05f, 1f)) }
        val scaledFallbackAmp = (fallbackAmplitude * scale).toInt().coerceIn(1, 255)
        if (cancelExisting) {
            HyperMiHapticBridge.stopDynamicIfActive()
            runCatching { vibrator.cancel() }
        }
        if (miHaptic != null && tryPlayMiHaptic(context, miHaptic, cancelExisting, level, scale)) {
            return
        }
        if (miHaptic == null) HyperMiHapticBridge.stopDynamicIfActive()
        if (scaledEnvelope != null && tryPlayEnvelope(vibrator, scaledEnvelope)) {
            return
        }
        if (scaledSteps.isNotEmpty() && supportsAll(vibrator, scaledSteps)) {
            val composed = buildCompositionEffect(scaledSteps)
            if (composed != null && runCatching { vibrator.vibrate(composed) }.isSuccess) {
                return
            }
        }
        if (scaledEnvelope != null && tryPlayAmplitudeWaveform(vibrator, scaledEnvelope)) {
            return
        }
        playOneShotOrView(vibrator, fallbackDurationMs, scaledFallbackAmp, fallbackView, fallbackConstant)
    }

    private fun scaleEnvelope(envelope: HyperEnvelopeSpec, scale: Float): HyperEnvelopeSpec {
        if (kotlin.math.abs(scale - 1f) < 0.01f) return envelope
        val points = envelope.points.map { p -> p.copy(intensity = (p.intensity * scale).coerceIn(0f, 1f)) }
        val amps = IntArray(envelope.waveformAmplitudes.size) { i ->
            val raw = envelope.waveformAmplitudes[i]
            if (raw <= 0) 0 else (raw * scale).toInt().coerceIn(1, 255)
        }
        return HyperEnvelopeSpec(envelope.initialSharpness, points, envelope.waveformTimingsMs, amps)
    }

    private fun tryPlayMiHaptic(
        context: Context,
        spec: HyperMiHapticSpec,
        cancelExisting: Boolean,
        level: Int,
        scale: Float,
    ): Boolean {
        val heJson = spec.heJson
        if (heJson != null && HyperMiHapticBridge.tryPlayHeJson(scaleHeJsonIntensity(heJson, scale), cancelExisting)) {
            return true
        }
        // 本次未走 HE（或 HE 失败）时结束共享 player 的会话，避免残留状态影响预置/组合通道。
        HyperMiHapticBridge.stopDynamicIfActive()
        val preset = spec.presetKey
        // 系统预置键没有连续的幅度参数；非标准档跳过预置，交给按档位缩放的包络/波形/单次震动。
        if (level == 1 && preset != null && HyperMiHapticBridge.tryPlayPreset(context, preset)) {
            return true
        }
        val fallbackPreset = spec.fallbackPresetKey
        if (level == 1 && fallbackPreset != null && fallbackPreset != preset) {
            return HyperMiHapticBridge.tryPlayPreset(context, fallbackPreset)
        }
        return false
    }

    private fun tryPlayEnvelope(vibrator: Vibrator, envelope: HyperEnvelopeSpec): Boolean {
        if (Build.VERSION.SDK_INT < 36 || envelope.points.isEmpty()) return false
        val caps = envelopeCapCache.getOrPut(vibrator.id) {
            VibratorEnvelopeApi36.readCapabilities(vibrator)
        }
        if (!caps.supported) return false
        return runCatching {
            val effect = VibratorEnvelopeApi36.buildEffect(envelope, caps) ?: return false
            vibrator.vibrate(effect)
            true
        }.getOrDefault(false)
    }

    private fun tryPlayAmplitudeWaveform(vibrator: Vibrator, envelope: HyperEnvelopeSpec): Boolean {
        if (!vibrator.hasAmplitudeControl()) return false
        val timings = envelope.waveformTimingsMs
        val amps = envelope.waveformAmplitudes
        if (timings.size < 2 || timings.size != amps.size) return false
        val effect = runCatching { VibrationEffect.createWaveform(timings, amps, -1) }.getOrNull() ?: return false
        return runCatching { vibrator.vibrate(effect) }.isSuccess
    }

    private fun buildCompositionEffect(steps: List<HyperPrimitiveStep>): VibrationEffect? = runCatching {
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

    private fun playOneShotOrView(
        vibrator: Vibrator,
        fallbackDurationMs: Long,
        fallbackAmplitude: Int,
        fallbackView: View?,
        fallbackConstant: Int,
    ) {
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

@RequiresApi(36)
private object VibratorEnvelopeApi36 {
    fun readCapabilities(vibrator: Vibrator): CachedEnvelopeCapabilities = runCatching {
        if (!vibrator.areEnvelopeEffectsSupported()) {
            return@runCatching CachedEnvelopeCapabilities(false, 0, 0L, 0L, 0L)
        }
        val info = vibrator.envelopeEffectInfo
        CachedEnvelopeCapabilities(
            supported = info.maxSize >= 2 && info.maxDurationMillis > 0L,
            maxControlPoints = info.maxSize,
            minPointDurationMs = info.minControlPointDurationMillis.coerceAtLeast(1L),
            maxPointDurationMs = info.maxControlPointDurationMillis.coerceAtLeast(1L),
            maxTotalDurationMs = info.maxDurationMillis.coerceAtLeast(1L),
        )
    }.getOrDefault(CachedEnvelopeCapabilities(false, 0, 0L, 0L, 0L))

    fun buildEffect(envelope: HyperEnvelopeSpec, caps: CachedEnvelopeCapabilities): VibrationEffect? {
        val maxPoints = minOf(caps.maxControlPoints, MAX_PORTABLE_ENVELOPE_POINTS)
        if (maxPoints < 2 || envelope.points.isEmpty()) return null
        val minDur = caps.minPointDurationMs.coerceAtLeast(1L)
        val maxDur = caps.maxPointDurationMs.coerceAtLeast(minDur)
        val sampled = if (envelope.points.size <= maxPoints) {
            envelope.points
        } else {
            val prefix = maxPoints - 1
            List(prefix) { i ->
                val idx = ((i.toDouble() / prefix) * (envelope.points.size - 1)).toInt()
                    .coerceIn(0, envelope.points.lastIndex - 1)
                envelope.points[idx]
            } + envelope.points.last()
        }
        if (sampled.size * minDur > caps.maxTotalDurationMs) return null
        val clamped = sampled.map { p ->
            HyperEnvelopePoint(
                intensity = p.intensity.coerceIn(0f, 1f),
                sharpness = p.sharpness.coerceIn(0f, 1f),
                durationMs = p.durationMs.coerceIn(minDur, maxDur),
            )
        }
        val total = clamped.sumOf { it.durationMs }
        val scaled = if (total <= caps.maxTotalDurationMs) {
            clamped
        } else {
            val factor = caps.maxTotalDurationMs.toDouble() / total.toDouble()
            clamped.map { it.copy(durationMs = (it.durationMs * factor).toLong().coerceIn(minDur, maxDur)) }
        }
        if (scaled.sumOf { it.durationMs } > caps.maxTotalDurationMs) return null
        val builder = VibrationEffect.BasicEnvelopeBuilder()
            .setInitialSharpness(envelope.initialSharpness.coerceIn(0f, 1f))
        scaled.forEachIndexed { idx, point ->
            val intensity = if (idx == scaled.lastIndex) 0f else point.intensity
            builder.addControlPoint(intensity, point.sharpness, point.durationMs)
        }
        return builder.build()
    }
}
