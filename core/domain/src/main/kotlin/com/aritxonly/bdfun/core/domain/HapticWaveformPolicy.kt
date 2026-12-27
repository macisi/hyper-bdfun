package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.SponsorSegment
import com.aritxonly.bdfun.core.model.video.VideoChapter

/** Android VibrationEffect.Composition 原语抽象（纯领域策略，无平台依赖）。 */
enum class HapticPrimitive {
    TICK,
    LOW_TICK,
    CLICK,
    THUD,
    QUICK_RISE,
}

data class HapticPrimitiveStep(
    val primitive: HapticPrimitive,
    val scale: Float,
    val delayMs: Int = 0,
)

data class HapticFallbackOneShot(
    val durationMs: Long,
    val amplitude: Int,
)

enum class HapticCue {
    TAP_LIGHT,
    TAB_SWITCH,
    SEARCH_INPUT,
    SWITCH_TOGGLE,
    LIKE,
    COIN,
    FAVORITE,
    PULL_REFRESH_THRESHOLD,
    SEEK_BOUNDARY_TICK,
    STEP_DETENT,
    BOUNDARY_LIMIT,
    HOLD_CONFIRM,
    TRIPLE_CHARGE_PULSE,
    TRIPLE_COMPLETE,
}

/**
 * 小米 X 轴线性马达波形策略：
 * - 轻点 / Tab 切换 / 搜索输入：极短清脆低幅 LOW_TICK；
 * - 点赞 / 投币 / 收藏 / 下拉刷新过阈值：区分强度与锐度；
 * - 进度条常规拖动：单次轻 TICK 棘轮；越过章节 / 空降助手边界：CLICK + TICK 双段确认；
 * - 一键三连蓄力递增微震 + 完成瞬间 QUICK_RISE + CLICK + THUD 组合重击。
 */
object HapticWaveformPolicy {
    fun stepsFor(cue: HapticCue, chargeStage: Int = 0): List<HapticPrimitiveStep> = when (cue) {
        HapticCue.TAP_LIGHT -> listOf(
            HapticPrimitiveStep(HapticPrimitive.LOW_TICK, 0.32f),
        )
        HapticCue.TAB_SWITCH -> listOf(
            HapticPrimitiveStep(HapticPrimitive.LOW_TICK, 0.38f),
        )
        HapticCue.SEARCH_INPUT -> listOf(
            HapticPrimitiveStep(HapticPrimitive.LOW_TICK, 0.26f),
        )
        HapticCue.SWITCH_TOGGLE -> listOf(
            HapticPrimitiveStep(HapticPrimitive.TICK, 0.44f),
        )
        HapticCue.LIKE -> listOf(
            HapticPrimitiveStep(HapticPrimitive.CLICK, 0.62f),
            HapticPrimitiveStep(HapticPrimitive.LOW_TICK, 0.35f, delayMs = 26),
        )
        HapticCue.COIN -> listOf(
            HapticPrimitiveStep(HapticPrimitive.QUICK_RISE, 0.48f),
            HapticPrimitiveStep(HapticPrimitive.CLICK, 0.78f, delayMs = 20),
        )
        HapticCue.FAVORITE -> listOf(
            HapticPrimitiveStep(HapticPrimitive.TICK, 0.46f),
            HapticPrimitiveStep(HapticPrimitive.THUD, 0.58f, delayMs = 20),
        )
        HapticCue.PULL_REFRESH_THRESHOLD -> listOf(
            HapticPrimitiveStep(HapticPrimitive.LOW_TICK, 0.40f),
            HapticPrimitiveStep(HapticPrimitive.CLICK, 0.68f, delayMs = 16),
        )
        HapticCue.SEEK_BOUNDARY_TICK -> listOf(
            HapticPrimitiveStep(HapticPrimitive.CLICK, 0.64f),
            HapticPrimitiveStep(HapticPrimitive.TICK, 0.70f, delayMs = 24),
        )
        HapticCue.STEP_DETENT -> listOf(
            HapticPrimitiveStep(HapticPrimitive.TICK, 0.46f),
        )
        HapticCue.BOUNDARY_LIMIT -> listOf(
            HapticPrimitiveStep(HapticPrimitive.THUD, 0.52f),
        )
        HapticCue.HOLD_CONFIRM -> listOf(
            HapticPrimitiveStep(HapticPrimitive.CLICK, 0.64f),
        )
        HapticCue.TRIPLE_CHARGE_PULSE -> when (chargeStage.coerceIn(0, 3)) {
            0 -> listOf(HapticPrimitiveStep(HapticPrimitive.LOW_TICK, 0.28f))
            1 -> listOf(HapticPrimitiveStep(HapticPrimitive.LOW_TICK, 0.44f))
            2 -> listOf(HapticPrimitiveStep(HapticPrimitive.TICK, 0.58f))
            else -> listOf(
                HapticPrimitiveStep(HapticPrimitive.TICK, 0.72f),
                HapticPrimitiveStep(HapticPrimitive.LOW_TICK, 0.46f, delayMs = 16),
            )
        }
        HapticCue.TRIPLE_COMPLETE -> listOf(
            HapticPrimitiveStep(HapticPrimitive.QUICK_RISE, 0.75f),
            HapticPrimitiveStep(HapticPrimitive.CLICK, 0.95f, delayMs = 18),
            HapticPrimitiveStep(HapticPrimitive.THUD, 1.0f, delayMs = 24),
        )
    }

    fun fallbackOneShotFor(cue: HapticCue, chargeStage: Int = 0): HapticFallbackOneShot = when (cue) {
        HapticCue.TAP_LIGHT -> HapticFallbackOneShot(10L, 48)
        HapticCue.TAB_SWITCH -> HapticFallbackOneShot(12L, 58)
        HapticCue.SEARCH_INPUT -> HapticFallbackOneShot(8L, 40)
        HapticCue.SWITCH_TOGGLE -> HapticFallbackOneShot(12L, 64)
        HapticCue.LIKE -> HapticFallbackOneShot(22L, 128)
        HapticCue.COIN -> HapticFallbackOneShot(28L, 156)
        HapticCue.FAVORITE -> HapticFallbackOneShot(24L, 118)
        HapticCue.PULL_REFRESH_THRESHOLD -> HapticFallbackOneShot(20L, 120)
        HapticCue.SEEK_BOUNDARY_TICK -> HapticFallbackOneShot(18L, 104)
        HapticCue.STEP_DETENT -> HapticFallbackOneShot(12L, 72)
        HapticCue.BOUNDARY_LIMIT -> HapticFallbackOneShot(16L, 84)
        HapticCue.HOLD_CONFIRM -> HapticFallbackOneShot(18L, 96)
        HapticCue.TRIPLE_CHARGE_PULSE -> when (chargeStage.coerceIn(0, 3)) {
            0 -> HapticFallbackOneShot(12L, 48)
            1 -> HapticFallbackOneShot(16L, 76)
            2 -> HapticFallbackOneShot(20L, 112)
            else -> HapticFallbackOneShot(24L, 148)
        }
        HapticCue.TRIPLE_COMPLETE -> HapticFallbackOneShot(140L, 255)
    }

    fun tripleChargeStage(elapsedMs: Float): Int = when {
        elapsedMs < 300f -> 0
        elapsedMs < 620f -> 1
        elapsedMs < 960f -> 2
        else -> 3
    }

    /** 长按三连蓄力节拍：随蓄力进度递增频率，临近引爆越来越急促。 */
    fun tripleChargeIntervalMs(elapsedMs: Float): Long = when (tripleChargeStage(elapsedMs)) {
        0 -> 260L
        1 -> 200L
        2 -> 145L
        else -> 95L
    }
}

/** 进度条拖动时检测章节节点与 SponsorBlock 空降片段边界跨越（带防抖节流）。 */
class SeekBoundaryTickTracker(
    private val debounceMs: Long = 65L,
) {
    private var lastTickAtMs: Long = Long.MIN_VALUE

    fun reset() {
        lastTickAtMs = Long.MIN_VALUE
    }

    fun onScrub(
        previousMs: Long,
        currentMs: Long,
        chapters: List<VideoChapter>,
        sponsorSegments: List<SponsorSegment>,
        nowMs: Long,
    ): Boolean {
        if (previousMs < 0L || currentMs < 0L || previousMs == currentMs) return false
        if (chapters.isEmpty() && sponsorSegments.isEmpty()) return false
        val crossed = crossedBoundary(previousMs, currentMs, chapters, sponsorSegments)
        if (!crossed) return false
        if (lastTickAtMs != Long.MIN_VALUE && nowMs - lastTickAtMs < debounceMs) return false
        lastTickAtMs = nowMs
        return true
    }

    private fun crossedBoundary(
        previousMs: Long,
        currentMs: Long,
        chapters: List<VideoChapter>,
        sponsorSegments: List<SponsorSegment>,
    ): Boolean {
        for (chapter in chapters) {
            if (isCrossed(previousMs, currentMs, chapter.startMs)) return true
            if (isCrossed(previousMs, currentMs, chapter.endMs)) return true
        }
        for (segment in sponsorSegments) {
            if (isCrossed(previousMs, currentMs, segment.startMs)) return true
            if (isCrossed(previousMs, currentMs, segment.endMs)) return true
        }
        return false
    }

    private fun isCrossed(previousMs: Long, currentMs: Long, boundaryMs: Long): Boolean {
        if (boundaryMs <= 0L) return false
        return (previousMs < boundaryMs && currentMs >= boundaryMs) ||
            (previousMs > boundaryMs && currentMs <= boundaryMs)
    }
}

/** 亮度/音量手势拖动 0%/100% 端点撞壁检测：只在首次触底/触顶那一帧返回 true，离开边界后自动复位。 */
class RatioBoundaryTracker(
    private val minEdge: Float = 0.005f,
    private val maxEdge: Float = 0.995f,
) {
    private var armedEdge: Int = 0

    fun reset(initialRatio: Float) {
        armedEdge = edgeOf(initialRatio)
    }

    fun onValue(ratio: Float): Boolean {
        val edge = edgeOf(ratio)
        if (edge == 0) {
            armedEdge = 0
            return false
        }
        if (edge == armedEdge) return false
        armedEdge = edge
        return true
    }

    private fun edgeOf(ratio: Float): Int = when {
        ratio <= minEdge -> -1
        ratio >= maxEdge -> 1
        else -> 0
    }
}
