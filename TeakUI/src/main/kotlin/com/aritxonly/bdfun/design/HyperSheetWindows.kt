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
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons
import com.aritxonly.teakui.modal.MiuixBottomSheet
import com.aritxonly.teakui.modal.SheetHeight
import com.aritxonly.teakui.modal.TeakActionSheet
import com.aritxonly.teakui.modal.TeakOverlaySheet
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

/**
 * 纯函数：根据主题明暗、模糊开关与是否启用背后压暗，解析 BottomSheet 与底页的视觉分离样式。
 * 无压暗（播放器/全半屏浮层）时提高不透明度并轻微提亮暗色面，强化圆角边缘与防透底阅读性。
 */
fun resolveHyperSheetSurfaceStyle(
    baseSurfaceContainer: Color,
    surfaceContainerHigh: Color,
    blurActive: Boolean,
    isDark: Boolean,
    dimBehind: Boolean,
): HyperSheetSurfaceStyle {
    val liftedDark = if (isDark) {
        val ratio = if (dimBehind) 0.45f else 0.75f
        lerp(baseSurfaceContainer, surfaceContainerHigh, ratio)
    } else {
        baseSurfaceContainer
    }
    val alpha = when {
        !blurActive -> 1f
        !dimBehind && isDark -> 0.92f
        !dimBehind && !isDark -> 0.94f
        dimBehind && isDark -> 0.86f
        else -> 0.90f
    }
    val containerColor = if (alpha < 1f) liftedDark.copy(alpha = alpha) else liftedDark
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
 * HyperOS 4 系统级模糊独立 BottomSheet。
 *
 * 在 Hyper 主题下直连 Miuix [WindowBottomSheet] + SurfaceFlinger `FLAG_BLUR_BEHIND`，
 * 不触发根页面 AGSL `LayerBackdrop` 离屏采样；半屏视频浮层使用较轻的 `12.dp` 背后模糊避免压暗画面。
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
    content: @Composable (PaddingValues) -> Unit,
) {
    if (LocalTeakThemeMode.current != ThemeMode.Hyper) {
        CompositionLocalProvider(LocalHyperSheetTitle provides title) {
            MiuixBottomSheet(
                show = show, title = title, onDismissRequest = onDismissRequest, onDismissFinished = onDismissFinished,
                modifier = modifier, startAction = startAction, endAction = endAction, allowDismiss = allowDismiss,
                sheetHeight = sheetHeight, maxBodyHeight = maxBodyHeight, enterFrom = enterFrom, bottomBar = bottomBar,
                headerContent = headerContent, sampleContentForBottomBar = sampleContentForBottomBar,
                contentFadeHeight = contentFadeHeight, content = content,
            )
        }
        return
    }
    val systemTop = maxOf(
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        WindowInsets.captionBar.asPaddingValues().calculateTopPadding(),
    )
    val bodyHeight = resolveHyperSheetBodyHeight(sheetHeight, LocalWindowInfo.current.containerDpSize.height, systemTop, maxBodyHeight)
    val headerAllowance = if (title != null || startAction != null || endAction != null) 82.dp else 24.dp
    val innerHeight = (bodyHeight - headerAllowance).coerceAtLeast(160.dp)
    val scheme = MiuixTheme.colorScheme
    val surfaceStyle = resolveHyperSheetSurfaceStyle(
        baseSurfaceContainer = scheme.surfaceContainer,
        surfaceContainerHigh = scheme.surfaceContainerHigh,
        blurActive = rememberHyperModalBlurActive(),
        isDark = scheme.background.luminance() < 0.5f,
        dimBehind = enableWindowDim,
    )
    val sheetCorner = 32.dp
    val animatedBehind = animateDpAsState(if (show) surfaceStyle.blurBehindRadiusDp else 0.dp, tween(180)).value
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
        ApplyHyperDialogWindowBlur(blurBehindRadius = animatedBehind)
        HyperSheetDialogBody(
            title = title, innerHeight = innerHeight, navBottom = navBottom,
            contentColor = scheme.onSurface, contentFadeHeight = contentFadeHeight,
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
        Column(modifier = Modifier.fillMaxWidth().height(innerHeight)) {
            headerContent()
            Box(Modifier.weight(1f).fillMaxWidth().hyperTopContentFade(contentFadeHeight)) {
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

private fun Modifier.hyperTopContentFade(fadeHeight: Dp): Modifier {
    if (fadeHeight <= 0.dp) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val mask = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.White),
                startY = 0f,
                endY = fadeHeight.toPx(),
            )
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
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hyper = LocalTeakThemeMode.current == ThemeMode.Hyper
    if (!hyper && onDismissFinished == null) {
        CompositionLocalProvider(LocalHyperSheetTitle provides (title ?: "操作")) {
            TeakActionSheet(visible = visible, onDismiss = onDismiss, title = title,
                allowDismiss = allowDismiss, maxBodyHeight = maxBodyHeight, content = content)
        }
        return
    }
    HyperWindowBottomSheet(
        show = visible,
        title = title ?: "操作",
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        allowDismiss = allowDismiss,
        maxBodyHeight = maxBodyHeight,
        enableWindowDim = enableWindowDim,
        startAction = {
            TeakIconButton(onClick = onDismiss, enabled = allowDismiss) {
                Icon(AdaptiveTeakUIIcons.current.Close, contentDescription = "关闭")
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 20.dp)
                .padding(bottom = if (hyper) 12.dp else 24.dp),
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
    if (LocalTeakThemeMode.current != ThemeMode.Hyper) {
        TeakOverlaySheet(visible = visible, title = title, onDismiss = onDismiss, modifier = modifier, content = content)
        return
    }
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
