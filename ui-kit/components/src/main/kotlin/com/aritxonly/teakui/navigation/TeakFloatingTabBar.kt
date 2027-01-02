package com.aritxonly.teakui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.LocalReducedMotion
import com.aritxonly.teakui.chrome.TeakMotionTokens
import com.aritxonly.teakui.material.GlassMaterialInteraction
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.TeakGlassSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

@Immutable
data class TeakFloatingTabItem(
    val key: String,
    val label: String,
    val selectedIcon: Painter,
    val unselectedIcon: Painter,
    val enabled: Boolean = true,
    val iconScale: Float = 1f,
    /** Null hides the badge; an empty label draws the red-dot variant. */
    val badge: String? = null,
)

enum class TeakFloatingTabLayout {
    Horizontal,
    Stacked,
}

private class FloatingTabBarStyle(
    val isDark: Boolean,
    val reducedMotion: Boolean,
    val contentColor: Color,
    val selectedContentColor: Color,
    val layout: TeakFloatingTabLayout,
)

internal class FloatingTabBarMotionContext(
    val motion: FloatingTabMotionState,
    val scope: CoroutineScope,
    val selectionAlpha: Float,
    val indicatorPressScale: Float,
    val panelReturnOffset: Animatable<Float, *>,
    val onPanelDragChange: (Float?) -> Unit,
)

/**
 * Deadliner's compact floating bottom tab bar for the MIUIX design system. A caller that enables
 * advanced material should register its content with a [LayerBackdrop] and either pass that
 * backdrop here or provide it through [LocalTeakBackdrop].
 *
 * 首页悬浮胶囊底栏移植并改造自 HyperPiliPlus 的原生实现，
 * 统一收进 TeakUI 供多个 App 复用；来源记录见 docs/PROVENANCE.md。
 */
@Composable
fun TeakFloatingTabBar(
    items: List<TeakFloatingTabItem>,
    selectedKey: String,
    onItemSelected: (TeakFloatingTabItem) -> Unit,
    modifier: Modifier = Modifier,
    layout: TeakFloatingTabLayout = TeakFloatingTabLayout.Horizontal,
    selectionVisible: Boolean = true,
    selectedContentColor: Color = Color.Unspecified,
    backdrop: Backdrop? = LocalTeakBackdrop.current,
    onItemDragged: (TeakFloatingTabItem) -> Unit = onItemSelected,
) {
    if (items.isEmpty()) return

    val currentOnItemDragged by rememberUpdatedState(onItemDragged)
    val selectedIndex = items.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    val isDark = MiuixTheme.colorScheme.onSurfaceContainer.luminance() > 0.5f
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val reducedMotion = LocalReducedMotion.current
    val style = FloatingTabBarStyle(
        isDark = isDark,
        reducedMotion = reducedMotion,
        contentColor = if (isDark) Color.White else Color.Black,
        selectedContentColor = selectedContentColor,
        layout = layout,
    )
    val motion = remember { FloatingTabMotionState(selectedIndex) }
    val panelReturnOffset = remember { Animatable(0f) }
    var directPanelDragOffset by remember { mutableStateOf<Float?>(null) }
    val motionScope = rememberCoroutineScope()

    LaunchedEffect(selectedIndex, reducedMotion) {
        motion.syncExternalSelection(selectedIndex, reducedMotion)
    }

    val indicatorPressScale by animateFloatAsState(
        targetValue = if (!reducedMotion && motion.isPressed) FloatingTabMotionDefaults.PressedScale else 1f,
        animationSpec = TeakMotionTokens.resolveMicroSpec(reducedMotion),
        label = "floating_tab_indicator_press_scale",
    )
    val selectionAlpha by animateFloatAsState(
        targetValue = if (selectionVisible) 1f else 0f,
        animationSpec = TeakMotionTokens.resolveComponentSpec(reducedMotion),
        label = "floating_tab_selection_visibility",
    )

    BoxWithConstraints(
        modifier = modifier
            .widthIn(
                max = minOf(
                    TeakFloatingTabBarDefaults.MaximumWidth,
                    TeakFloatingTabBarDefaults.MaximumItemWidth * items.size,
                ),
            )
            .fillMaxWidth()
            .height(TeakFloatingTabBarDefaults.CurrentHeight),
    ) {
        val panelWidthPx = constraints.maxWidth.toFloat()
        val motionContext = FloatingTabBarMotionContext(
            motion = motion,
            scope = motionScope,
            selectionAlpha = selectionAlpha,
            indicatorPressScale = indicatorPressScale,
            panelReturnOffset = panelReturnOffset,
            onPanelDragChange = { directPanelDragOffset = it },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset {
                    val dragFraction = if (reducedMotion) 0f else floatingTabPanelDragFraction(
                        directPanelDragOffset ?: panelReturnOffset.value, panelWidthPx,
                    )
                    val offsetPx = FloatingTabMotionDefaults.MaximumPanelOffsetDp.dp.toPx() *
                        sign(dragFraction) * EaseOut.transform(abs(dragFraction))
                    IntOffset(offsetPx.roundToInt(), 0)
                }
                .teakFloatingNavigationShadow(shape = TeakFloatingTabBarDefaults.ContainerShape, isDark = isDark),
        ) {
            TeakGlassSurface(
                modifier = Modifier.fillMaxSize(),
                shape = TeakFloatingTabBarDefaults.ContainerShape,
                interaction = GlassMaterialInteraction(
                    refractionScale = if (!reducedMotion && motion.isPressed) 1.06f else 1f,
                    highlightScale = if (!reducedMotion && motion.isPressed) 1.04f else 1f,
                ),
                backdrop = backdrop,
            ) {}
            FloatingTabBarInteractiveRow(
                items = items,
                selectedIndex = selectedIndex,
                currentSelectedIndex = { currentSelectedIndex },
                selectionVisible = selectionVisible,
                style = style,
                motionContext = motionContext,
                onItemSelected = onItemSelected,
                onItemDragged = { currentOnItemDragged(it) },
            )
        }
    }
}

@Composable
private fun FloatingTabBarInteractiveRow(
    items: List<TeakFloatingTabItem>,
    selectedIndex: Int,
    currentSelectedIndex: () -> Int,
    selectionVisible: Boolean,
    style: FloatingTabBarStyle,
    motionContext: FloatingTabBarMotionContext,
    onItemSelected: (TeakFloatingTabItem) -> Unit,
    onItemDragged: (TeakFloatingTabItem) -> Unit,
) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    // 角标要绘在玻璃底片的裁剪边界外。
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = TeakFloatingTabBarDefaults.HorizontalContentPadding,
                    vertical = TeakFloatingTabBarDefaults.VerticalContentPadding,
                ),
        ) {
            val itemWidth = maxWidth / items.size
            val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
            val indicatorColor = if (style.isDark) {
                Color.White.copy(alpha = 0.13f)
            } else {
                Color.Black.copy(alpha = 0.075f)
            }
            FloatingTabIndicator(
                itemWidth = itemWidth,
                itemWidthPx = itemWidthPx,
                reducedMotion = style.reducedMotion,
                indicatorColor = indicatorColor,
                motionContext = motionContext,
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .floatingTabDragGesture(
                        items = items,
                        itemWidthPx = itemWidthPx,
                        isLtr = isLtr,
                        selectionVisible = selectionVisible,
                        reducedMotion = style.reducedMotion,
                        motionContext = motionContext,
                        currentSelectedIndex = currentSelectedIndex,
                        onItemDragged = onItemDragged,
                    )
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val selected = selectionVisible && index == selectedIndex
                    FloatingTabItemContent(
                        item = item,
                        selected = selected,
                        selectedPressProgress = if (selected && motionContext.motion.isPressed) 1f else 0f,
                        contentColor = style.contentColor,
                        selectedContentColor = style.selectedContentColor,
                        layout = style.layout,
                        onClick = { onItemSelected(item) },
                        modifier = Modifier
                            .width(itemWidth)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingTabIndicator(
    itemWidth: Dp,
    itemWidthPx: Float,
    reducedMotion: Boolean,
    indicatorColor: Color,
    motionContext: FloatingTabBarMotionContext,
) {
    val motion = motionContext.motion
    Box(
        modifier = Modifier
            .offset {
                // 弹簧只移动指示器，在放置阶段读取位置可避免整行 Tab 逐帧重组。
                val x = itemWidth * motion.visualPosition -
                    TeakFloatingTabBarDefaults.IndicatorHorizontalOverflow
                IntOffset(x.roundToPx(), 0)
            }
            .width(itemWidth + TeakFloatingTabBarDefaults.IndicatorHorizontalOverflow * 2)
            .fillMaxHeight()
            .graphicsLayer {
                val deform = floatingTabDropletDeformation(
                    dragVelocityPxPerSecond = motion.velocityPxPerSecond,
                    springVelocityTabsPerSecond = motion.position.velocity,
                    tabWidthPx = itemWidthPx,
                    position = motion.visualPosition,
                    isDragging = motion.isDragging,
                    reducedMotion = reducedMotion,
                )
                alpha = motionContext.selectionAlpha
                scaleX = motionContext.indicatorPressScale * (1f + deform.stretchX)
                scaleY = motionContext.indicatorPressScale * (1f - deform.squashY)
                transformOrigin = TransformOrigin(deform.originX, 0.5f)
            }
            .clip(TeakFloatingTabBarDefaults.IndicatorShape)
            .background(indicatorColor),
    )
}

private fun Modifier.floatingTabDragGesture(
    items: List<TeakFloatingTabItem>,
    itemWidthPx: Float,
    isLtr: Boolean,
    selectionVisible: Boolean,
    reducedMotion: Boolean,
    motionContext: FloatingTabBarMotionContext,
    currentSelectedIndex: () -> Int,
    onItemDragged: (TeakFloatingTabItem) -> Unit,
): Modifier = pointerInput(items, itemWidthPx, isLtr, selectionVisible, reducedMotion) {
    val motion = motionContext.motion
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!selectionVisible) return@awaitEachGesture
        val indicatorStartPx = if (isLtr) {
            motion.visualPosition * itemWidthPx
        } else {
            (items.lastIndex - motion.visualPosition) * itemWidthPx
        }
        if (down.position.x !in indicatorStartPx..(indicatorStartPx + itemWidthPx)) {
            return@awaitEachGesture
        }

        motion.press()
        val downX = down.position.x
        val startPosition = motion.visualPosition
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(down.uptimeMillis, down.position)
        var dragging = false
        var cancelled = false
        var latestDragPx = 0f

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) {
                cancelled = true
                break
            }
            velocityTracker.addPosition(change.uptimeMillis, change.position)
            val totalDragPx = change.position.x - downX
            if (!dragging && abs(totalDragPx) > viewConfiguration.touchSlop) {
                dragging = true
                motion.startDrag()
            }
            if (dragging) {
                change.consume()
                latestDragPx = totalDragPx
                motionContext.onPanelDragChange(if (reducedMotion) 0f else totalDragPx)
                val physicalVelocity = velocityTracker.calculateVelocity().x
                val logicalDirection = if (isLtr) 1f else -1f
                motion.dragTo(
                    positionInTabs = startPosition + totalDragPx / itemWidthPx * logicalDirection,
                    tabCount = items.size,
                    velocityPxPerSecond = physicalVelocity,
                )
            }
            if (!change.pressed) break
        }

        if (dragging && !cancelled) {
            val targetIndex = resolveFloatingTabTarget(
                position = motion.visualPosition,
                tabCount = items.size,
                enabledIndices = items.indices.filter { items[it].enabled },
            )
            motion.finishGesture(targetIndex)
            motionContext.scope.launch { motion.settleTo(targetIndex, reducedMotion) }
            onItemDragged(items[targetIndex])
        } else {
            motion.cancelGesture()
            if (cancelled) {
                motionContext.scope.launch { motion.settleTo(currentSelectedIndex(), reducedMotion) }
            }
        }
        motionContext.scope.launch {
            motionContext.panelReturnOffset.snapTo(if (reducedMotion) 0f else latestDragPx)
            motionContext.onPanelDragChange(null)
            motionContext.panelReturnOffset.animateTo(
                targetValue = 0f,
                animationSpec = TeakMotionTokens.resolveComponentSpec(reducedMotion, visibilityThreshold = 0.5f),
            )
        }
    }
}
