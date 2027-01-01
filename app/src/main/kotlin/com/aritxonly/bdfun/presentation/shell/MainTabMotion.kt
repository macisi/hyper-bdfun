package com.aritxonly.bdfun

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.MainNavigationPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 底部主页面分页控制器：支持点击切页与可选的手势横滑跟手切页。 */
@Stable
internal class MainTabMotion(val pageCount: Int, initial: Int = 0) {
    private val offset = Animatable(initial.toFloat())
    val position get() = offset.value
    var settledPage by mutableIntStateOf(initial)
        private set
    val currentPage get() = settledPage
    var targetPage by mutableIntStateOf(initial)
        private set
    var isDragging by mutableStateOf(false)
        private set
    val isScrollInProgress get() = isDragging || offset.isRunning || settledPage != targetPage

    suspend fun animateScrollToPage(index: Int) {
        isDragging = false
        targetPage = index
        // 这里的单位是页，原来按像素设置的 1f 阈值会让短距离切页直接跳到终点。
        offset.animateTo(index.toFloat(), spring(stiffness = 343f, visibilityThreshold = .0008f))
        settledPage = index
    }

    suspend fun scrollToPage(index: Int) {
        isDragging = false
        targetPage = index
        offset.snapTo(index.toFloat())
        settledPage = index
    }

    suspend fun beginDrag(): Float {
        isDragging = true
        offset.stop()
        targetPage = settledPage
        return offset.value
    }

    suspend fun snapDrag(targetPosition: Float) {
        if (!isDragging) return
        val clamped = targetPosition.coerceIn(0f, (pageCount - 1).coerceAtLeast(0).toFloat())
        offset.snapTo(clamped)
    }

    suspend fun finishDrag(velocityPagesPerSec: Float): Int {
        val next = MainNavigationPolicy.resolveMainTabSwipeTarget(
            settledPage = settledPage,
            currentPosition = offset.value,
            velocityPagesPerSec = velocityPagesPerSec,
            pageCount = pageCount,
        )
        animateScrollToPage(next)
        return next
    }

    companion object {
        fun saver(count: Int) = Saver<MainTabMotion, Int>(
            save = { it.settledPage }, restore = { MainTabMotion(count, it.coerceIn(0, count - 1)) },
        )
    }
}

@Composable
internal fun MainTabLayers(
    pager: MainTabMotion,
    retained: Int,
    swipeEnabled: Boolean = false,
    onSwipePageChanged: (Int) -> Unit = {},
    content: @Composable (Int) -> Unit,
) {
    val direction = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Ltr) 1 else -1
    val scope = rememberCoroutineScope()
    val latestOnSwipePageChanged by rememberUpdatedState(onSwipePageChanged)
    // 整条内容带在绘制阶段只平移一次。逐页更新 translationX 会在每帧重新分发
    // 所有卡片的全局坐标，引起图片、菜单锚点和玻璃采样范围的重复计算。
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .mainTabHorizontalSwipe(
                enabled = swipeEnabled && pager.pageCount > 1,
                pager = pager,
                direction = direction,
                scope = scope,
                onPageChanged = { latestOnSwipePageChanged(it) },
            )
            .drawWithContent {
                val shift = (pager.settledPage - pager.position) * size.width * direction
                translate(left = shift) { this@drawWithContent.drawContent() }
            },
    ) {
        repeat(pager.pageCount) { page ->
            if (page <= retained || page == pager.settledPage || page == pager.targetPage || pager.isDragging) key(page) {
                val semantics = if (page == pager.settledPage) Modifier else Modifier.clearAndSetSemantics {}
                // 静止时只放置当前页。隐藏页保留状态和测量结果，不接收动态页的边缘手势。
                Box(Modifier.fillMaxSize().then(semantics).layout { measurable, constraints ->
                    val child = measurable.measure(constraints)
                    layout(child.width, child.height) {
                        val delta = page - pager.settledPage
                        if (delta == 0 || pager.isScrollInProgress) {
                            child.placeWithLayer(delta * child.width * direction, 0) {
                                clip = true
                                // 移动时复用页面纹理，避免顶栏、底栏反复采样时重绘整屏卡片。
                                compositingStrategy = if (pager.isScrollInProgress) CompositingStrategy.Offscreen
                                    else CompositingStrategy.Auto
                            }
                        }
                    }
                }) { content(page) }
            }
        }
        // 松手后的弹性回位期锁定点击，防止误点途经页面；主动拖拽时不盖拦截层以免打断手势。
        if (pager.isScrollInProgress && !pager.isDragging) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
    }
}

private fun Modifier.mainTabHorizontalSwipe(
    enabled: Boolean,
    pager: MainTabMotion,
    direction: Int,
    scope: CoroutineScope,
    onPageChanged: (Int) -> Unit,
): Modifier {
    if (!enabled) return this
    return pointerInput(pager, direction) {
        awaitEachGesture {
            trackMainTabSwipeGesture(pager, direction, scope, onPageChanged)
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.trackMainTabSwipeGesture(
    pager: MainTabMotion,
    direction: Int,
    scope: CoroutineScope,
    onPageChanged: (Int) -> Unit,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    val edgeGuardPx = 32.dp.toPx()
    val widthPx = size.width.toFloat().coerceAtLeast(1f)
    if (down.position.x < edgeGuardPx || down.position.x > widthPx - edgeGuardPx) return
    val touchSlop = viewConfiguration.touchSlop
    val tracker = VelocityTracker()
    var dragging = false
    var dragStartPage = pager.settledPage
    var startPos = pager.position
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Main)
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) {
            if (dragging) finishSwipeDrag(pager, tracker, widthPx, direction, dragStartPage, scope, onPageChanged)
            break
        }
        if (change.isConsumed) {
            if (dragging) finishSwipeDrag(pager, tracker, widthPx, direction, dragStartPage, scope, onPageChanged)
            break
        }
        val dx = change.position.x - down.position.x
        val dy = change.position.y - down.position.y
        if (!dragging) {
            if (abs(dy) > touchSlop && abs(dy) >= abs(dx)) break
            if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.15f) {
                val movePages = -(dx * direction)
                if ((pager.settledPage == 0 && movePages < 0f) ||
                    (pager.settledPage >= pager.pageCount - 1 && movePages > 0f)
                ) break
                dragging = true
                tracker.addPosition(down.uptimeMillis, down.position)
                dragStartPage = pager.settledPage
                scope.launch(start = CoroutineStart.UNDISPATCHED) { startPos = pager.beginDrag() }
            }
        }
        if (dragging) {
            if (change.positionChanged()) tracker.addPosition(change.uptimeMillis, change.position)
            val nextPos = startPos - (dx * direction) / widthPx
            scope.launch(start = CoroutineStart.UNDISPATCHED) { pager.snapDrag(nextPos) }
            change.consume()
        }
    }
}

private fun finishSwipeDrag(
    pager: MainTabMotion,
    tracker: VelocityTracker,
    widthPx: Float,
    direction: Int,
    startPage: Int,
    scope: CoroutineScope,
    onPageChanged: (Int) -> Unit,
) {
    val velocityX = tracker.calculateVelocity().x
    val velocityPagesPerSec = -(velocityX * direction) / widthPx
    scope.launch {
        val settled = pager.finishDrag(velocityPagesPerSec)
        if (settled != startPage) onPageChanged(settled)
    }
}

/** 预先测量顶栏，隐藏时不放置、不参与点击和玻璃采样，切页无需重建整组按钮。 */
internal fun Modifier.placeVisibleChrome(visible: () -> Boolean) = layout { measurable, constraints ->
    val bar = measurable.measure(constraints)
    layout(bar.width, bar.height) { if (visible()) bar.placeRelative(0, 0) }
}
