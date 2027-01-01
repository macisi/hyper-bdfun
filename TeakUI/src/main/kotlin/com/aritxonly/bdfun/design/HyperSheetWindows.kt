package com.aritxonly.bdfun.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor as MaterialContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons
import com.aritxonly.teakui.modal.SheetHeight
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

/** 当前独立 BottomSheet 顶栏标题，供内嵌设置面板避免重复渲染同名分区标题。 */
val LocalHyperSheetTitle = compositionLocalOf<String?> { null }

/** 解析后的 HyperOS 4 BottomSheet 表面层级样式（底色、顶部/侧边描边、向上投影及背后模糊半径）。 */
@Immutable
data class HyperSheetSurfaceStyle(
    val containerColor: Color,
    val edgeBorderColor: Color,
    val topShadowColor: Color,
    val blurBehindRadiusDp: Dp,
)

/** HyperOS 4 弹层内二级卡片色：浅色 `#FFFFFF`（浮于 `#F3F3F3`），深色 `#363636`（浮于 `#242424`）。 */
fun resolveHyperSheetCardColor(surfaceContainer: Color, surfaceContainerHigh: Color, isDark: Boolean): Color =
    if (isDark) surfaceContainerHigh else surfaceContainer

@Composable
fun hyperSheetCardColor(): Color = MiuixTheme.colorScheme.let {
    resolveHyperSheetCardColor(it.surfaceContainer, it.surfaceContainerHigh, it.background.luminance() < 0.5f)
}

/**
 * 纯函数：根据主题明暗、模糊开关与是否启用背后压暗，解析 BottomSheet 与底页的视觉分离样式。
 * 无压暗（播放器/半屏浮层）时提高不透明度并强化边框与顶阴影，同时严格保持 `#242424` 暗色底板与二级卡片的色阶差。
 */
fun resolveHyperSheetSurfaceStyle(
    baseSurfaceContainer: Color,
    blurActive: Boolean,
    isDark: Boolean,
    dimBehind: Boolean,
): HyperSheetSurfaceStyle {
    val alpha = when {
        !blurActive -> 1f
        !dimBehind && isDark -> 0.92f
        !dimBehind && !isDark -> 0.94f
        dimBehind && isDark -> 0.86f
        else -> 0.90f
    }
    val containerColor = if (alpha < 1f) baseSurfaceContainer.copy(alpha = alpha) else baseSurfaceContainer
    val edgeBorderColor = when {
        isDark && !dimBehind -> Color.White.copy(alpha = 0.16f)
        isDark && dimBehind -> Color.White.copy(alpha = 0.12f)
        !isDark && !dimBehind -> Color.Black.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.06f)
    }
    val topShadowColor = when {
        isDark && !dimBehind -> Color.Black.copy(alpha = 0.42f)
        isDark && dimBehind -> Color.Black.copy(alpha = 0.28f)
        !isDark && !dimBehind -> Color.Black.copy(alpha = 0.14f)
        else -> Color.Black.copy(alpha = 0.10f)
    }
    val blurBehindRadiusDp = if (dimBehind) 26.dp else 18.dp
    return HyperSheetSurfaceStyle(
        containerColor = containerColor,
        edgeBorderColor = edgeBorderColor,
        topShadowColor = topShadowColor,
        blurBehindRadiusDp = blurBehindRadiusDp,
    )
}

/** 纯函数：计算独立 BottomSheet 主体目标高度，兼顾 FULL/MEDIUM 与视频半屏上限。 */
fun resolveHyperSheetBodyHeight(
    sheetHeight: SheetHeight,
    windowHeight: Dp,
    systemTop: Dp,
    maxBodyHeight: Dp?,
): Dp {
    val topInset = systemTop.coerceAtLeast(0.dp) + if (sheetHeight == SheetHeight.FULL) 8.dp else 0.dp
    val maxAvailable = (windowHeight - topInset - 8.dp).coerceAtLeast(0.dp)
    val natural = if (sheetHeight == SheetHeight.FULL) maxAvailable else minOf(600.dp, maxAvailable)
    return maxBodyHeight?.let { minOf(it, maxAvailable) } ?: natural
}

/**
 * 纯函数：解析独立 BottomSheet 当前生效的背后模糊半径。
 * 显式关闭时即使处于展示态也归零，避免退出动画或重组期间残留整窗模糊。
 */
internal fun resolveHyperSheetBlurBehindDp(
    visible: Boolean,
    blurEnabled: Boolean,
    blurBehindRadiusDp: Dp,
): Dp = if (visible && blurEnabled) blurBehindRadiusDp else 0.dp

/**
 * HyperOS 4 系统级模糊独立 BottomSheet。
 *
 * 在 Hyper 主题下直连 Miuix [WindowBottomSheet] + SurfaceFlinger `FLAG_BLUR_BEHIND`，
 * 不触发根页面 AGSL `LayerBackdrop` 离屏采样；半屏视频浮层使用较轻的背后模糊避免压暗画面。
 * 需要保留底层视频原貌的弹层（如合集）可显式关闭整窗模糊，表面色会回退为不透明保证可读性。
 */
@Composable
fun HyperWindowBottomSheet(
    show: Boolean,
    title: String? = null,
    onDismissRequest: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    startAction: @Composable (() -> Unit)? = null,
    endAction: @Composable (() -> Unit)? = null,
    allowDismiss: Boolean = true,
    sheetHeight: SheetHeight = SheetHeight.MEDIUM,
    maxBodyHeight: Dp? = null,
    enterFrom: Rect? = null,
    bottomBar: @Composable () -> Unit = {},
    headerContent: @Composable () -> Unit = {},
    sampleContentForBottomBar: Boolean = false,
    contentFadeHeight: Dp = 24.dp,
    enableWindowDim: Boolean = (maxBodyHeight == null),
    enableWindowBlur: Boolean = true,
    wrapContent: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val systemTop = maxOf(
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        WindowInsets.captionBar.asPaddingValues().calculateTopPadding(),
    )
    val bodyHeight = resolveHyperSheetBodyHeight(sheetHeight, LocalWindowInfo.current.containerDpSize.height, systemTop, maxBodyHeight)
    val headerAllowance = if (title != null || startAction != null || endAction != null) 82.dp else 24.dp
    val innerHeight = (bodyHeight - headerAllowance).coerceAtLeast(160.dp)
    val scheme = MiuixTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val surfaceStyle = resolveHyperSheetSurfaceStyle(
        baseSurfaceContainer = if (isDark) scheme.surfaceContainer else scheme.background,
        blurActive = rememberHyperModalBlurActive(enabled = enableWindowBlur),
        isDark = isDark,
        dimBehind = enableWindowDim,
    )
    val sheetCorner = 32.dp
    val animatedBehind = animateDpAsState(
        resolveHyperSheetBlurBehindDp(show, enableWindowBlur, surfaceStyle.blurBehindRadiusDp),
        tween(180),
    ).value
    val navBottom = rememberHyperSheetNavBottom()

    WindowBottomSheet(
        show = show,
        modifier = modifier.hyperSheetBoundaryEdge(sheetCorner, surfaceStyle.edgeBorderColor, surfaceStyle.topShadowColor),
        title = title,
        startAction = startAction?.let { action -> { Box(Modifier.padding(start = 16.dp)) { action() } } },
        endAction = endAction?.let { action -> { Box(Modifier.padding(end = 16.dp)) { action() } } },
        backgroundColor = surfaceStyle.containerColor,
        enableWindowDim = enableWindowDim,
        cornerRadius = sheetCorner,
        sheetMaxWidth = 560.dp,
        dragHandleColor = scheme.onSurface,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        outsideMargin = DpSize(0.dp, 0.dp),
        insideMargin = DpSize(0.dp, 0.dp),
        allowDismiss = allowDismiss,
    ) {
        ApplyHyperDialogWindowBlur(blurBehindRadius = animatedBehind, enabled = enableWindowBlur)
        HyperSheetDialogBody(
            title = title, innerHeight = innerHeight, navBottom = navBottom,
            contentColor = scheme.onSurface, contentFadeHeight = contentFadeHeight,
            wrapContent = wrapContent,
            headerContent = headerContent, bottomBar = bottomBar, content = content,
        )
    }
}

/** 纯函数：计算独立 BottomSheet 内容区底部留白，避让手势导航条并兼容带 bottomBar 的弹层。 */
fun resolveHyperSheetContentBottom(hasBottomBar: Boolean, contentFadeHeight: Dp, navBottom: Dp): Dp = when {
    hasBottomBar -> 0.dp
    contentFadeHeight > 0.dp -> (navBottom.coerceAtLeast(0.dp) + 20.dp).coerceAtLeast(28.dp)
    else -> navBottom.coerceAtLeast(0.dp)
}

@Composable
private fun HyperSheetDialogBody(
    title: String?,
    innerHeight: Dp,
    navBottom: Dp,
    contentColor: Color,
    contentFadeHeight: Dp,
    wrapContent: Boolean = false,
    headerContent: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val dialogNavBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val missingDialogNav = (navBottom - dialogNavBottom).coerceAtLeast(0.dp)
    val hasBottomBar = bottomBarHeightPx > 0
    val contentBottom = resolveHyperSheetContentBottom(hasBottomBar, contentFadeHeight, navBottom)
    CompositionLocalProvider(
        MaterialContentColor provides contentColor,
        MiuixContentColor provides contentColor,
        LocalHyperSheetTitle provides title,
    ) {
        Column(modifier = Modifier.fillMaxWidth().then(if (wrapContent) Modifier.heightIn(max = innerHeight) else Modifier.height(innerHeight))) {
            headerContent()
            Box(Modifier.weight(1f, fill = !wrapContent).fillMaxWidth().hyperContentEdgeFade(contentFadeHeight, if (hasBottomBar) 14.dp else 0.dp)) {
                content(PaddingValues(top = contentFadeHeight, bottom = contentBottom))
            }
            Box(if (hasBottomBar && missingDialogNav > 0.dp) Modifier.padding(bottom = missingDialogNav) else Modifier) {
                Box(Modifier.onSizeChanged { bottomBarHeightPx = it.height }) { bottomBar() }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun rememberHyperSheetNavBottom(): Dp {
    val visible = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val ignoring = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val inset = maxOf(visible, ignoring)
    if (inset > 0.dp) return inset
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density) {
        val id = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        if (id > 0) with(density) { context.resources.getDimensionPixelSize(id).toDp() } else 0.dp
    }
}

private fun Modifier.hyperSheetBoundaryEdge(
    cornerRadius: Dp,
    borderColor: Color,
    topShadowColor: Color,
): Modifier = drawWithContent {
    val cornerPx = cornerRadius.toPx().coerceAtMost(size.width / 2f)
    if (topShadowColor.alpha > 0f) {
        val outerPath = Path().apply {
            addSquircleRect(
                width = size.width,
                height = size.height + cornerPx,
                topLeft = cornerPx,
                topRight = cornerPx,
                bottomRight = 0f,
                bottomLeft = 0f,
            )
        }
        drawIntoCanvas { canvas ->
            canvas.save()
            canvas.clipPath(outerPath, ClipOp.Difference)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.BLACK
                setShadowLayer(20.dp.toPx(), 0f, (-4).dp.toPx(), topShadowColor.toArgb())
            }
            canvas.nativeCanvas.drawPath(outerPath.asAndroidPath(), paint)
            canvas.restore()
        }
    }
    drawContent()
    if (borderColor.alpha > 0f) {
        val strokePx = 0.75.dp.toPx()
        val half = strokePx / 2f
        val innerCorner = (cornerPx - half).coerceAtLeast(0f)
        val rimPath = Path().apply {
            addSquircleRect(
                width = (size.width - strokePx).coerceAtLeast(0f),
                height = size.height + cornerPx,
                topLeft = innerCorner,
                topRight = innerCorner,
                bottomRight = 0f,
                bottomLeft = 0f,
            )
        }
        clipRect(0f, 0f, size.width, size.height) {
            translate(left = half, top = half) {
                drawPath(rimPath, color = borderColor, style = Stroke(width = strokePx))
            }
        }
    }
}

private fun Modifier.hyperContentEdgeFade(topFade: Dp, bottomFade: Dp): Modifier {
    if (topFade <= 0.dp && bottomFade <= 0.dp) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val h = size.height.coerceAtLeast(1f)
            val topStop = (topFade.toPx() / h).coerceIn(0f, 0.45f)
            val bottomStop = (1f - bottomFade.toPx() / h).coerceIn(maxOf(topStop, 0.55f), 1f)
            val stops = buildList {
                if (topStop > 0f) { add(0f to Color.Transparent); add(topStop to Color.White) } else add(0f to Color.White)
                if (bottomStop < 1f) { add(bottomStop to Color.White); add(1f to Color.Transparent) } else add(1f to Color.White)
            }
            val mask = Brush.verticalGradient(*stops.toTypedArray(), startY = 0f, endY = h)
            onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
}

/** HyperOS 4 系统级模糊操作 Sheet（替代 TeakActionSheet）。 */
@Composable
fun HyperActionSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String? = null,
    allowDismiss: Boolean = true,
    maxBodyHeight: Dp? = null,
    enableWindowDim: Boolean = (maxBodyHeight == null),
    enableWindowBlur: Boolean = true,
    onDismissFinished: (() -> Unit)? = null,
    wrapContent: Boolean = false,
    contentFadeHeight: Dp = 24.dp,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    HyperWindowBottomSheet(
        show = visible,
        title = title ?: "操作",
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        allowDismiss = allowDismiss,
        maxBodyHeight = maxBodyHeight,
        enableWindowDim = enableWindowDim,
        enableWindowBlur = enableWindowBlur,
        wrapContent = wrapContent,
        contentFadeHeight = contentFadeHeight,
        bottomBar = bottomBar,
        startAction = {
            TeakIconButton(onClick = onDismiss, enabled = allowDismiss) {
                Icon(AdaptiveTeakUIIcons.current.Close, contentDescription = "关闭")
            }
        },
    ) { padding ->
        Column(
            Modifier
                .then(if (wrapContent) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp),
            content = content,
        )
    }
}

/** HyperOS 4 系统级模糊内容标题 Sheet（替代 TeakOverlaySheet）。 */
@Composable
fun HyperOverlaySheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    HyperWindowBottomSheet(
        show = visible,
        title = title,
        onDismissRequest = onDismiss,
        sheetHeight = SheetHeight.FULL,
    ) { padding ->
        Box(modifier = modifier.fillMaxSize().padding(padding)) {
            content()
        }
    }
}
