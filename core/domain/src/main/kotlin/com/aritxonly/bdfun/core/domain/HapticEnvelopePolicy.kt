package com.aritxonly.bdfun.core.domain

import kotlin.math.roundToInt

/** API 36 BasicEnvelopeBuilder 单个控制点：感知强度、锐度与到达该点的时长。 */
data class HapticEnvelopePoint(
    val intensity: Float,
    val sharpness: Float,
    val durationMs: Long,
)

/** 连续包络震动曲线（最后一个控制点恒为 `intensity = 0f` 收尾）。 */
data class HapticEnvelopeSpec(
    val initialSharpness: Float,
    val points: List<HapticEnvelopePoint>,
)

/** 从 VibratorEnvelopeEffectInfo 提取的硬件包络能力约束。 */
data class HapticEnvelopeCapabilities(
    val maxControlPoints: Int,
    val minPointDurationMs: Long,
    val maxPointDurationMs: Long,
    val maxTotalDurationMs: Long,
)

/** 面向 AMPLITUDE_CONTROL 马达的连续振幅波形（timings/amplitudes 对齐）。 */
data class HapticAmplitudeWaveform(
    val timingsMs: LongArray,
    val amplitudes: IntArray,
)

private const val MAX_PORTABLE_ENVELOPE_POINTS = 16

/**
 * PWLE 连续包络震动与多段振幅波形策略：
 * - 短促轻点（TAP_LIGHT / TAB_SWITCH / SEARCH_INPUT）保持单点干脆触发，返回 `null`；
 * - 社交交互、下拉阈值、章节刻度、一键三连蓄力/引爆返回平滑连续包络，兼顾 API 36 PWLE 与 HAL 振幅降级。
 */
object HapticEnvelopePolicy {
    fun envelopeFor(cue: HapticCue, chargeStage: Int = 0): HapticEnvelopeSpec? = when (cue) {
        HapticCue.TAP_LIGHT,
        HapticCue.TAB_SWITCH,
        HapticCue.SEARCH_INPUT,
        HapticCue.SWITCH_TOGGLE,
        HapticCue.STEP_DETENT,
        HapticCue.BOUNDARY_LIMIT,
        HapticCue.HOLD_CONFIRM -> null

        HapticCue.LIKE -> HapticEnvelopeSpec(
            initialSharpness = 0.72f,
            points = listOf(
                HapticEnvelopePoint(0.70f, 0.85f, 12L),
                HapticEnvelopePoint(0.28f, 0.45f, 16L),
                HapticEnvelopePoint(0.45f, 0.65f, 14L),
                HapticEnvelopePoint(0f, 0.25f, 18L),
            ),
        )

        HapticCue.COIN -> HapticEnvelopeSpec(
            initialSharpness = 0.40f,
            points = listOf(
                HapticEnvelopePoint(0.48f, 0.62f, 16L),
                HapticEnvelopePoint(0.86f, 0.90f, 16L),
                HapticEnvelopePoint(0f, 0.35f, 22L),
            ),
        )

        HapticCue.FAVORITE -> HapticEnvelopeSpec(
            initialSharpness = 0.60f,
            points = listOf(
                HapticEnvelopePoint(0.55f, 0.75f, 14L),
                HapticEnvelopePoint(0.68f, 0.28f, 20L),
                HapticEnvelopePoint(0f, 0.18f, 24L),
            ),
        )

        HapticCue.PULL_REFRESH_THRESHOLD -> HapticEnvelopeSpec(
            initialSharpness = 0.55f,
            points = listOf(
                HapticEnvelopePoint(0.45f, 0.65f, 12L),
                HapticEnvelopePoint(0.76f, 0.88f, 16L),
                HapticEnvelopePoint(0f, 0.30f, 18L),
            ),
        )

        HapticCue.SEEK_BOUNDARY_TICK -> HapticEnvelopeSpec(
            initialSharpness = 0.90f,
            points = listOf(
                HapticEnvelopePoint(0.72f, 0.96f, 10L),
                HapticEnvelopePoint(0.18f, 0.60f, 10L),
                HapticEnvelopePoint(0.54f, 0.88f, 10L),
                HapticEnvelopePoint(0f, 0.40f, 14L),
            ),
        )

        HapticCue.TRIPLE_CHARGE_PULSE -> chargeEnvelope(chargeStage.coerceIn(0, 3))

        HapticCue.TRIPLE_COMPLETE -> HapticEnvelopeSpec(
            initialSharpness = 0.45f,
            points = listOf(
                HapticEnvelopePoint(0.42f, 0.58f, 22L),
                HapticEnvelopePoint(0.78f, 0.82f, 26L),
                HapticEnvelopePoint(1.00f, 0.94f, 28L),
                HapticEnvelopePoint(0.86f, 0.28f, 34L),
                HapticEnvelopePoint(0.32f, 0.16f, 32L),
                HapticEnvelopePoint(0f, 0.10f, 28L),
            ),
        )
    }

    fun adaptForCapabilities(
        spec: HapticEnvelopeSpec,
        caps: HapticEnvelopeCapabilities,
    ): HapticEnvelopeSpec? {
        val allowedCount = minOf(caps.maxControlPoints, MAX_PORTABLE_ENVELOPE_POINTS)
        if (allowedCount < 2 || caps.maxTotalDurationMs <= 0L || spec.points.isEmpty()) return null
        val minDur = caps.minPointDurationMs.coerceAtLeast(1L)
        val maxDur = caps.maxPointDurationMs.coerceAtLeast(minDur)

        val sampled = downsamplePreservingLast(spec.points, allowedCount)
        if (sampled.size * minDur > caps.maxTotalDurationMs) return null

        val clamped = sampled.map { point ->
            HapticEnvelopePoint(
                intensity = point.intensity.coerceIn(0f, 1f),
                sharpness = point.sharpness.coerceIn(0f, 1f),
                durationMs = point.durationMs.coerceIn(minDur, maxDur),
            )
        }
        val normalizedLast = clamped.dropLast(1) + clamped.last().copy(intensity = 0f)
        val total = normalizedLast.sumOf { it.durationMs }
        val scaled = if (total <= caps.maxTotalDurationMs) {
            normalizedLast
        } else {
            val scale = caps.maxTotalDurationMs.toDouble() / total.toDouble()
            normalizedLast.map { p ->
                p.copy(durationMs = (p.durationMs * scale).toLong().coerceIn(minDur, maxDur))
            }
        }
        if (scaled.sumOf { it.durationMs } > caps.maxTotalDurationMs) return null
        return HapticEnvelopeSpec(spec.initialSharpness.coerceIn(0f, 1f), scaled)
    }

    fun toAmplitudeWaveform(spec: HapticEnvelopeSpec): HapticAmplitudeWaveform {
        val valid = spec.points.filter { it.durationMs > 0L }
        if (valid.isEmpty()) return HapticAmplitudeWaveform(LongArray(0), IntArray(0))
        val timings = LongArray(valid.size) { index -> valid[index].durationMs }
        val amplitudes = IntArray(valid.size) { index ->
            val intensity = valid[index].intensity.coerceIn(0f, 1f)
            if (intensity <= 0.01f) 0 else (intensity * 255f).roundToInt().coerceIn(1, 255)
        }
        return HapticAmplitudeWaveform(timings, amplitudes)
    }

    private fun chargeEnvelope(stage: Int): HapticEnvelopeSpec = when (stage) {
        0 -> HapticEnvelopeSpec(
            initialSharpness = 0.45f,
            points = listOf(
                HapticEnvelopePoint(0.32f, 0.55f, 12L),
                HapticEnvelopePoint(0f, 0.25f, 14L),
            ),
        )
        1 -> HapticEnvelopeSpec(
            initialSharpness = 0.55f,
            points = listOf(
                HapticEnvelopePoint(0.48f, 0.68f, 14L),
                HapticEnvelopePoint(0f, 0.30f, 16L),
            ),
        )
        2 -> HapticEnvelopeSpec(
            initialSharpness = 0.68f,
            points = listOf(
                HapticEnvelopePoint(0.64f, 0.80f, 16L),
                HapticEnvelopePoint(0.24f, 0.45f, 12L),
                HapticEnvelopePoint(0f, 0.30f, 16L),
            ),
        )
        else -> HapticEnvelopeSpec(
            initialSharpness = 0.78f,
            points = listOf(
                HapticEnvelopePoint(0.80f, 0.90f, 18L),
                HapticEnvelopePoint(0.42f, 0.62f, 14L),
                HapticEnvelopePoint(0f, 0.32f, 18L),
            ),
        )
    }

    private fun downsamplePreservingLast(
        points: List<HapticEnvelopePoint>,
        maxCount: Int,
    ): List<HapticEnvelopePoint> {
        if (points.size <= maxCount) return points
        val prefixCount = maxCount - 1
        val result = ArrayList<HapticEnvelopePoint>(maxCount)
        for (i in 0 until prefixCount) {
            val srcIndex = ((i.toDouble() / prefixCount) * (points.size - 1)).toInt()
                .coerceIn(0, points.lastIndex - 1)
            result.add(points[srcIndex])
        }
        result.add(points.last())
        return result
    }
}
