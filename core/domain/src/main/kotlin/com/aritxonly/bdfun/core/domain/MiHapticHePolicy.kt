package com.aritxonly.bdfun.core.domain

import java.util.Locale

/** MiHaptic HE 1.0 连续事件曲线控制点（Time 单位 ms，Intensity 范围 0.0..1.0，Frequency 偏移/频率整数）。 */
data class MiHapticCurvePoint(
    val timeMs: Int,
    val intensity: Double,
    val frequency: Int,
)

/** MiHaptic HE 1.0 事件定义（transient 或 continuous）。 */
sealed interface MiHapticEvent {
    val relativeTimeMs: Int
    val intensity: Int
    val frequency: Int

    data class Transient(
        override val relativeTimeMs: Int,
        override val intensity: Int,
        override val frequency: Int,
    ) : MiHapticEvent

    data class Continuous(
        override val relativeTimeMs: Int,
        val durationMs: Int,
        override val intensity: Int,
        override val frequency: Int,
        val curve: List<MiHapticCurvePoint>,
    ) : MiHapticEvent
}

/**
 * 澎湃 OS 4 双通道触感映射与 MiHaptic (RichTap 2.0) HE 1.0 波形策略（偏克制清脆风格）：
 * - L1 微触 / L2 常规拖动刻度：优先使用 `miui.util.HapticFeedbackUtil` 系统 HAL 预置波形，零解析开销且与系统同源；
 * - 章节 / 空降边界：使用双段瞬态 HE 波形与常规刻度区分，`gear_heavy` 预置兜底；
 * - L3 情感确认（点赞/投币/收藏）/ L4 仪式高潮（一键三连蓄力+引爆）：生成严格符合 HyperOS 4
 *   `DynamicEffect.create(String)` 校验规则的 HE 1.0 JSON（连续曲线强制 4..16 点且起止强度归零）。
 */
object MiHapticHePolicy {
    fun presetKeyFor(cue: HapticCue): String? = when (cue) {
        HapticCue.TAP_LIGHT,
        HapticCue.SEARCH_INPUT -> "tap_light"
        HapticCue.TAB_SWITCH -> "flick_light"
        HapticCue.SWITCH_TOGGLE -> "switch"
        HapticCue.SEEK_BOUNDARY_TICK -> "gear_heavy"
        HapticCue.STEP_DETENT -> "mesh_normal"
        HapticCue.PULL_REFRESH_THRESHOLD -> "popup_normal"
        HapticCue.BOUNDARY_LIMIT -> "boundary_spatial"
        HapticCue.HOLD_CONFIRM -> "hold"
        HapticCue.LIKE,
        HapticCue.COIN,
        HapticCue.FAVORITE,
        HapticCue.TRIPLE_CHARGE_PULSE,
        HapticCue.TRIPLE_COMPLETE -> null
    }

    /** 当设备不支持 HapticPlayer 时，为 L3/L4 提供的系统预置兜底键（优于普通振幅降级）。 */
    fun fallbackPresetKeyFor(cue: HapticCue): String? = when (cue) {
        HapticCue.LIKE -> "popup_light"
        HapticCue.COIN -> "popup_normal"
        HapticCue.FAVORITE -> "tap_normal"
        HapticCue.TRIPLE_CHARGE_PULSE -> "mesh_light"
        HapticCue.TRIPLE_COMPLETE -> "mesh_heavy"
        else -> presetKeyFor(cue)
    }

    fun eventsFor(cue: HapticCue, chargeStage: Int = 0): List<MiHapticEvent>? = when (cue) {
        HapticCue.LIKE -> listOf(
            MiHapticEvent.Transient(relativeTimeMs = 0, intensity = 62, frequency = 84),
            MiHapticEvent.Transient(relativeTimeMs = 28, intensity = 28, frequency = 56),
        )

        HapticCue.COIN -> listOf(
            MiHapticEvent.Transient(relativeTimeMs = 0, intensity = 42, frequency = 52),
            MiHapticEvent.Transient(relativeTimeMs = 24, intensity = 76, frequency = 92),
        )

        HapticCue.FAVORITE -> listOf(
            MiHapticEvent.Transient(relativeTimeMs = 0, intensity = 48, frequency = 78),
            MiHapticEvent.Continuous(
                relativeTimeMs = 18,
                durationMs = 32,
                intensity = 54,
                frequency = 28,
                curve = listOf(
                    MiHapticCurvePoint(0, 0.0, 6),
                    MiHapticCurvePoint(10, 0.85, 0),
                    MiHapticCurvePoint(22, 0.40, -6),
                    MiHapticCurvePoint(32, 0.0, -10),
                ),
            ),
        )

        HapticCue.SEEK_BOUNDARY_TICK -> listOf(
            MiHapticEvent.Transient(relativeTimeMs = 0, intensity = 72, frequency = 96),
            MiHapticEvent.Transient(relativeTimeMs = 32, intensity = 44, frequency = 58),
        )

        HapticCue.TRIPLE_CHARGE_PULSE -> chargeEvents(chargeStage.coerceIn(0, 3))

        HapticCue.TRIPLE_COMPLETE -> listOf(
            MiHapticEvent.Continuous(
                relativeTimeMs = 0,
                durationMs = 42,
                intensity = 82,
                frequency = 66,
                curve = listOf(
                    MiHapticCurvePoint(0, 0.0, -8),
                    MiHapticCurvePoint(14, 0.65, 6),
                    MiHapticCurvePoint(30, 0.95, 20),
                    MiHapticCurvePoint(42, 0.0, 26),
                ),
            ),
            MiHapticEvent.Transient(relativeTimeMs = 44, intensity = 94, frequency = 88),
            MiHapticEvent.Continuous(
                relativeTimeMs = 52,
                durationMs = 68,
                intensity = 68,
                frequency = 26,
                curve = listOf(
                    MiHapticCurvePoint(0, 0.0, 6),
                    MiHapticCurvePoint(16, 0.88, 0),
                    MiHapticCurvePoint(42, 0.35, -8),
                    MiHapticCurvePoint(68, 0.0, -14),
                ),
            ),
        )

        else -> null
    }

    fun heJsonFor(cue: HapticCue, chargeStage: Int = 0): String? {
        val events = eventsFor(cue, chargeStage) ?: return null
        return serializeHe10(description = cue.name.lowercase(Locale.ROOT), events = events)
    }

    fun serializeHe10(description: String, events: List<MiHapticEvent>): String {
        val limited = events.take(16)
        val sb = StringBuilder(256)
        sb.append("{\"Metadata\":{\"Version\":1,\"Created\":\"2026-01-01\",\"Description\":\"")
        sb.append(description)
        sb.append("\"},\"Pattern\":[")
        limited.forEachIndexed { index, event ->
            if (index > 0) sb.append(',')
            appendEvent(sb, event)
        }
        sb.append("]}")
        return sb.toString()
    }

    private fun appendEvent(sb: StringBuilder, event: MiHapticEvent) {
        val relTime = event.relativeTimeMs.coerceIn(0, 50_000)
        val intensity = event.intensity.coerceIn(0, 100)
        val frequency = event.frequency.coerceIn(0, 100)
        when (event) {
            is MiHapticEvent.Transient -> {
                sb.append("{\"Event\":{\"Type\":\"transient\",\"RelativeTime\":")
                sb.append(relTime)
                sb.append(",\"Parameters\":{\"Intensity\":")
                sb.append(intensity)
                sb.append(",\"Frequency\":")
                sb.append(frequency)
                sb.append("}}}")
            }

            is MiHapticEvent.Continuous -> {
                val duration = event.durationMs.coerceIn(1, 5_000)
                sb.append("{\"Event\":{\"Type\":\"continuous\",\"RelativeTime\":")
                sb.append(relTime)
                sb.append(",\"Duration\":")
                sb.append(duration)
                sb.append(",\"Parameters\":{\"Intensity\":")
                sb.append(intensity)
                sb.append(",\"Frequency\":")
                sb.append(frequency)
                sb.append(",\"Curve\":[")
                event.curve.take(16).forEachIndexed { idx, pt ->
                    if (idx > 0) sb.append(',')
                    sb.append("{\"Time\":")
                    sb.append(pt.timeMs.coerceIn(0, duration))
                    sb.append(",\"Intensity\":")
                    sb.append(formatCurveIntensity(pt.intensity.coerceIn(0.0, 1.0)))
                    sb.append(",\"Frequency\":")
                    sb.append(pt.frequency.coerceIn(-100, 100))
                    sb.append('}')
                }
                sb.append("]}}}")
            }
        }
    }

    private fun formatCurveIntensity(value: Double): String =
        if (value <= 0.0001) "0" else String.format(Locale.US, "%.2f", value)

    private fun chargeEvents(stage: Int): List<MiHapticEvent> = when (stage) {
        0 -> listOf(
            MiHapticEvent.Transient(relativeTimeMs = 0, intensity = 28, frequency = 56),
        )
        1 -> listOf(
            MiHapticEvent.Transient(relativeTimeMs = 0, intensity = 44, frequency = 68),
        )
        2 -> listOf(
            MiHapticEvent.Continuous(
                relativeTimeMs = 0,
                durationMs = 26,
                intensity = 58,
                frequency = 74,
                curve = listOf(
                    MiHapticCurvePoint(0, 0.0, -4),
                    MiHapticCurvePoint(8, 0.72, 4),
                    MiHapticCurvePoint(18, 0.92, 12),
                    MiHapticCurvePoint(26, 0.0, 16),
                ),
            ),
        )
        else -> listOf(
            MiHapticEvent.Continuous(
                relativeTimeMs = 0,
                durationMs = 32,
                intensity = 74,
                frequency = 84,
                curve = listOf(
                    MiHapticCurvePoint(0, 0.0, -4),
                    MiHapticCurvePoint(10, 0.78, 6),
                    MiHapticCurvePoint(22, 1.0, 16),
                    MiHapticCurvePoint(32, 0.0, 20),
                ),
            ),
            MiHapticEvent.Transient(relativeTimeMs = 36, intensity = 42, frequency = 90),
        )
    }
}
