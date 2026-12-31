package com.aritxonly.bdfun.presentation.pgc

import com.aritxonly.teakui.teakContainerShape
import androidx.compose.ui.graphics.Shape
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** 顶部头图的一张：横版封面 + 标题 + 一句推荐语。 */
internal data class BangumiBannerItem(
    val image: String,
    val title: String,
    val subtitle: String,
    val seasonId: Long,
)

/** 在已确认的扇形比例上整体放大 10%：卡宽、间距、高度、圆角、字号一起放大。 */
private const val FAN_SCALE = 1.1f

/** 单张卡占舞台宽度的比例；中间那张要撑住画面主体。 */
private const val CARD_WIDTH_RATIO = 0.72f * FAN_SCALE

/** 相邻槽位的水平间距，相对卡片宽度；两侧各露出一小条且整排不超出屏幕。 */
private const val SPACING_TO_CARD = 0.15f

/** 宽屏上限，兼顾平板竖屏与横屏时的头图张力，不至两侧偏空或高得离谱。 */
private val MaxCardWidth = 440.dp

/** 卡片高度之外的舞台余量，给透视倾斜留一点呼吸空间。 */
private val StageExtraHeight = 40.dp * FAN_SCALE

/** 相机距离（越大透视越轻）；默认值 8 对这么大的卡片太近，近边会明显放大、底边下坠。 */
internal const val CARD_CAMERA_DISTANCE = 36f * FAN_SCALE

/** 自动切换间隔：留出动画时间后整体约 3.8 秒一张，与改造前一致。 */
private const val CYCLE_MS = 3_200L

/** 手动点卡/划动后暂停自动切换的时长；期间再操作会重新计时。 */
private const val MANUAL_PAUSE_MS = 8_000L
private const val EXIT_TRAVEL_MS = 420
private const val PER_SLOT_MS = 180

internal val CardShape: Shape
    @Composable get() = teakContainerShape(13.dp)
private val FanEasing = CubicBezierEasing(0.32f, 0.04f, 0.22f, 1f)

/**
 * 番剧页顶部的扇形卡片：中间一张摆正，左右各两张像折屏一样绕竖轴向内收，
 * 最后一张停在右侧隐藏位等待入场。
 *
 * 切换时所有卡片沿同一方向移动一个槽位：出场的卡继续向内旋转并淡出，
 * 右（左）侧那张则转回 0°、放大、升到最前，落到中间。点侧边卡可以主动摆正，
 * 点中间卡打开对应番剧。
 */
@Composable
internal fun BangumiBanner(
    items: List<BangumiBannerItem>,
    onOpen: (Long) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val visibleRadius = when {
            maxWidth >= 840.dp -> 4f
            maxWidth >= 600.dp -> 3f
            else -> 2f
        }
        val slotCount = when {
            maxWidth >= 840.dp -> 10
            maxWidth >= 600.dp -> 8
            else -> BANGUMI_FAN_SLOT_COUNT
        }
        BangumiBannerContent(
            items = items,
            maxStageWidth = maxWidth,
            visibleRadius = visibleRadius,
            slotCount = slotCount,
            onOpen = onOpen,
        )
    }
}

@Composable
private fun BangumiBannerContent(
    items: List<BangumiBannerItem>,
    maxStageWidth: Dp,
    visibleRadius: Float,
    slotCount: Int,
    onOpen: (Long) -> Unit,
) {
    val fan = remember(items, slotCount) { items.distinctBy { it.seasonId }.take(slotCount) }
    if (fan.isEmpty()) {
        BangumiBannerPlaceholder()
        return
    }
    // 简介是后补的：用 seasonId 作为焦点状态的 key，标题/简介更新时不重置轮播位置。
    val fanIds = remember(fan) { fan.map { it.seasonId } }
    val count = fan.size
    val canCycle = count == slotCount
    val focus = remember(fanIds) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var pausedUntil by remember(fanIds) { mutableLongStateOf(0L) }
    BangumiBannerAutoCycle(fanIds, canCycle, focus, pausedUntil)

    fun pauseAuto() {
        pausedUntil = SystemClock.elapsedRealtime() + MANUAL_PAUSE_MS
    }

    val activeDot by remember(focus, count, canCycle) {
        derivedStateOf {
            if (count <= 0) 0
            else if (canCycle) Math.floorMod(focus.value.roundToInt(), count)
            else ((count - 1) / 2).coerceIn(0, count - 1)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BangumiFanStage(
            maxStageWidth = maxStageWidth,
            fan = fan,
            canCycle = canCycle,
            focus = focus,
            visibleRadius = visibleRadius,
            onSelect = { index ->
                val item = fan[index]
                val target = focus.targetValue
                val targetSlot = bangumiFanSlot(index, target, count, visibleRadius)
                if (!canCycle || abs(targetSlot) < 0.5f) {
                    onOpen(item.seasonId)
                } else {
                    pauseAuto()
                    scope.launch { focus.animateTo(target + targetSlot, fanTween(targetSlot)) }
                }
            },
            onSwipe = { direction ->
                if (canCycle) {
                    pauseAuto()
                    scope.launch { focus.animateTo(focus.targetValue + direction, fanTween(1f)) }
                }
            },
        )
        if (count > 1) BangumiBannerDots(count = count, activeIndex = activeDot)
    }
}

@Composable
private fun BangumiBannerAutoCycle(
    fanIds: List<Long>,
    canCycle: Boolean,
    focus: Animatable<Float, AnimationVector1D>,
    pausedUntil: Long,
) {
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(fanIds, canCycle, focused, pausedUntil) {
        if (!canCycle || !focused) return@LaunchedEffect
        if (!focus.isRunning && focus.value != focus.targetValue) focus.snapTo(focus.value.roundToInt().toFloat())
        while (isActive) {
            val remaining = pausedUntil - SystemClock.elapsedRealtime()
            delay(maxOf(CYCLE_MS, remaining))
            if (SystemClock.elapsedRealtime() < pausedUntil) continue
            focus.animateTo(focus.targetValue + 1f, fanTween(1f))
        }
    }
}

@Composable
private fun BangumiBannerDots(count: Int, activeIndex: Int) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val selected = index == activeIndex
            Box(
                modifier = Modifier
                    .width(if (selected) 14.dp else 4.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.primary else colors.onBackground.copy(alpha = 0.18f)),
            )
        }
    }
}

@Composable
private fun BangumiFanStage(
    maxStageWidth: Dp,
    fan: List<BangumiBannerItem>,
    canCycle: Boolean,
    focus: Animatable<Float, AnimationVector1D>,
    visibleRadius: Float,
    onSelect: (Int) -> Unit,
    onSwipe: (Int) -> Unit,
) {
    // 卡片保持原有大小；宽屏只是把更多卡延伸到左右两侧，不缩小。
    val cardWidth = (maxStageWidth * CARD_WIDTH_RATIO).coerceAtMost(MaxCardWidth)
    val cardHeight = cardWidth * 9f / 16f
    val stageHeight = cardHeight + StageExtraHeight
    val density = LocalDensity.current
    val spacingPx = with(density) { (cardWidth * SPACING_TO_CARD).toPx() }
    val swipeThresholdPx = with(density) { 42.dp.toPx() }

    Box(
        Modifier
            .fillMaxWidth()
            .height(stageHeight)
            .bangumiFanSwipe(canCycle, swipeThresholdPx, onSwipe),
        contentAlignment = Alignment.Center,
    ) {
        BangumiFanCards(fan, canCycle, focus, visibleRadius, cardWidth, cardHeight, spacingPx, onSelect)
    }
}

private fun Modifier.bangumiFanSwipe(
    canCycle: Boolean,
    swipeThresholdPx: Float,
    onSwipe: (Int) -> Unit,
): Modifier = pointerInput(canCycle, onSwipe) {
    // 左/右划切换整组卡片；用 Initial pass 观察并在横向意图明确时消费，
    // 否则外层主 tab 的 HorizontalPager 会把这次滑动当成切换「首页/动态」。
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var totalX = 0f
        var totalY = 0f
        var claimed = false
        var switched = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            totalX += change.positionChange().x
            totalY += change.positionChange().y
            if (!claimed && abs(totalX) > viewConfiguration.touchSlop && abs(totalX) > abs(totalY)) {
                claimed = true
            }
            if (claimed) {
                change.consume()
                if (!switched && abs(totalX) >= swipeThresholdPx) {
                    onSwipe(if (totalX < 0f) 1 else -1)
                    switched = true
                }
            }
            if (event.changes.none { it.pressed }) break
        }
    }
}

@Composable
private fun BangumiFanCards(
    fan: List<BangumiBannerItem>,
    canCycle: Boolean,
    focus: Animatable<Float, AnimationVector1D>,
    visibleRadius: Float,
    cardWidth: Dp,
    cardHeight: Dp,
    spacingPx: Float,
    onSelect: (Int) -> Unit,
) {
    // 保留相邻卡在扇形中的原始位置，再复用它的显示列表平滑过渡到前景。
    // 整数槽位才更新层级，反向切换沿相同路径返回，无需二次解码图片。
    val base by remember(focus) { derivedStateOf { floor(focus.value) } }
    val incoming = rememberGraphicsLayer()
    fan.forEachIndexed { index, item ->
        val slot = if (canCycle) bangumiFanSlot(index, base, fan.size, visibleRadius)
        else index - (fan.size - 1) / 2f
        key(item.seasonId) {
            BangumiFanCard(
                item = item, slot = slot, incoming = if (canCycle && slot == 1f) incoming else null,
                focus = focus, index = index, count = fan.size, radius = visibleRadius,
                cardWidth = cardWidth, cardHeight = cardHeight, spacingPx = spacingPx,
                onClick = { onSelect(index) },
            )
        }
    }
    if (canCycle) {
        Box(
            Modifier.fillMaxSize().zIndex(11f)
                .graphicsLayer { alpha = fanBlend((focus.value - base - .08f) / .84f) }
                .drawWithContent {
                    translate(
                        left = ((size.width - incoming.size.width) * .5f).roundToInt().toFloat(),
                        top = ((size.height - incoming.size.height) * .5f).roundToInt().toFloat(),
                    ) { drawLayer(incoming) }
                },
        )
    }
}

/** 位移越大动画越长，点两张之外的卡时不会显得急停。 */
private fun fanTween(distance: Float): TweenSpec<Float> =
    tween(
        durationMillis = EXIT_TRAVEL_MS + (abs(distance) * PER_SLOT_MS).roundToInt(),
        easing = FanEasing,
    )
