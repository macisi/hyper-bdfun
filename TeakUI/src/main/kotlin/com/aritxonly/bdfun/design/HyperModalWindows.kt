package com.aritxonly.bdfun.design

import android.view.Gravity
import android.view.WindowManager
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor as MaterialContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.TeakDialogActions
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.modal.AlertDialog as TeakLegacyAlertDialog
import com.aritxonly.teakui.modal.TeakAnchoredGlassMenu
import com.aritxonly.teakui.modal.TeakWindowDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlin.math.roundToInt

/** 判断当前宿主窗口与用户设置是否具备激活 HyperOS 4 系统级 WindowBlur 的条件。 */
@Composable
fun rememberHyperModalBlurActive(enabled: Boolean = true): Boolean {
    val materialEnabled = LocalTeakMaterialSpec.current.blurEnabled && enabled
    val crossWindowEnabled = rememberCrossWindowBlurEnabled()
    return materialEnabled && crossWindowEnabled
}

/**
 * HyperOS 4 系统级模糊独立 AlertDialog。
 *
 * 在 Hyper 主题下直连 Miuix [WindowDialog] + SurfaceFlinger [WindowManager.LayoutParams.FLAG_BLUR_BEHIND]，
 * 绕开应用内 AGSL LayerBackdrop 离屏采样。Color / Origin 主题保持原有适配行为。
 */
@Composable
fun HyperAlertDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    renderTextContentInMiuix: Boolean = false,
    miuixTitle: String? = null,
    miuixSummary: String? = null,
    miuixMaxWidth: Dp = 360.dp,
) {
    if (LocalTeakThemeMode.current != ThemeMode.Hyper) {
        TeakLegacyAlertDialog(
            show = show,
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            title = title,
            text = text,
            shape = shape,
            containerColor = containerColor,
            renderTextContentInMiuix = renderTextContentInMiuix,
            miuixTitle = miuixTitle,
            miuixSummary = miuixSummary,
            miuixMaxWidth = miuixMaxWidth,
        )
        return
    }
    val blurActive = rememberHyperModalBlurActive()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val modalBg = resolveHyperModalContainerColor(
        baseColor = MiuixTheme.colorScheme.surfaceContainer,
        blurActive = blurActive,
        isDark = isDark,
        lightAlpha = 0.82f,
        darkAlpha = 0.76f,
    )
    val behindBlur by animateDpAsState(if (show) 26.dp else 0.dp, tween(180))
    val showInlineTitle = title != null && miuixTitle == null
    val showInlineText = text != null && (renderTextContentInMiuix || miuixSummary == null)
    val hasTextAboveActions = showInlineTitle || showInlineText || miuixTitle != null || miuixSummary != null

    WindowDialog(
        show = show,
        modifier = modifier,
        title = miuixTitle,
        summary = miuixSummary,
        backgroundColor = modalBg,
        onDismissRequest = onDismissRequest,
        maxWidth = miuixMaxWidth,
    ) {
        ApplyHyperDialogWindowBlur(blurBehindRadius = behindBlur)
        CompositionLocalProvider(
            MaterialContentColor provides MiuixTheme.colorScheme.onSurface,
            MiuixContentColor provides MiuixTheme.colorScheme.onSurface,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (title != null && miuixTitle == null) title()
                if (text != null && (renderTextContentInMiuix || miuixSummary == null)) text()
                TeakDialogActions(
                    modifier = Modifier.fillMaxWidth().padding(top = if (hasTextAboveActions) 24.dp else 0.dp),
                    horizontalSpacing = 12.dp,
                    dismiss = dismissButton?.let { btn -> { slot -> Box(slot) { btn() } } },
                    confirm = { slot -> Box(slot) { confirmButton() } },
                )
            }
        }
    }
}

/** HyperOS 4 系统级模糊独立窗口 Dialog（无 AGSL 采样）。 */
@Composable
fun HyperWindowDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    insideMargin: DpSize? = null,
    blurBehindRadius: Dp = 26.dp,
    content: @Composable () -> Unit,
) {
    if (LocalTeakThemeMode.current != ThemeMode.Hyper) {
        TeakWindowDialog(
            show = show,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            insideMargin = insideMargin,
            content = content,
        )
        return
    }
    val blurActive = rememberHyperModalBlurActive()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val modalBg = resolveHyperModalContainerColor(
        baseColor = MiuixTheme.colorScheme.surfaceContainer,
        blurActive = blurActive,
        isDark = isDark,
        lightAlpha = 0.82f,
        darkAlpha = 0.76f,
    )
    val behindBlur by animateDpAsState(if (show) blurBehindRadius else 0.dp, tween(180))

    WindowDialog(
        show = show,
        title = title,
        summary = summary,
        backgroundColor = modalBg,
        onDismissRequest = onDismissRequest,
        insideMargin = insideMargin ?: DialogDefaults.insideMargin,
    ) {
        ApplyHyperDialogWindowBlur(blurBehindRadius = behindBlur)
        CompositionLocalProvider(
            MaterialContentColor provides MiuixTheme.colorScheme.onSurface,
            MiuixContentColor provides MiuixTheme.colorScheme.onSurface,
        ) {
            content()
        }
    }
}

/**
 * HyperOS 4 有界硬件模糊锚定悬浮菜单。
 *
 * 使用精确 WRAP_CONTENT 定位的独立 Dialog + [android.view.Window.setBackgroundBlurRadius]，
 * 只在圆角菜单区域内触发 SurfaceFlinger 硬件模糊（可透过 Live / SurfaceView 视频实时模糊），
 * 彻底移除全屏菜单的 AGSL LayerBackdrop 离屏开销。
 */
@Composable
fun HyperAnchoredGlassMenu(
    visible: Boolean,
    onDismiss: () -> Unit,
    anchorInWindow: Rect,
    modifier: Modifier = Modifier,
    minWidth: Dp = 168.dp,
    maxWidth: Dp = 300.dp,
    maxHeight: Dp = 420.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalTeakThemeMode.current != ThemeMode.Hyper) {
        TeakAnchoredGlassMenu(
            visible = visible,
            onDismiss = onDismiss,
            anchorInWindow = anchorInWindow,
            modifier = modifier,
            minWidth = minWidth,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            content = content,
        )
        return
    }
    var mounted by remember { mutableStateOf(false) }
    if (visible) mounted = true
    LaunchedEffect(visible) {
        if (!visible && mounted) {
            delay(220)
            if (!visible) mounted = false
        }
    }
    if (!mounted) return

    val orientation = LocalConfiguration.current.orientation
    key(orientation) {
        HyperAnchoredMenuDialog(
            visible = visible,
            onDismiss = onDismiss,
            anchorInWindow = anchorInWindow,
            modifier = modifier,
            minWidth = minWidth,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            content = content,
        )
    }
}

@Composable
private fun HyperAnchoredMenuDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    anchorInWindow: Rect,
    modifier: Modifier,
    minWidth: Dp,
    maxWidth: Dp,
    maxHeight: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cornerRadius = 20.dp
    val shape = RoundedCornerShape(cornerRadius)
    val blurActive = rememberHyperModalBlurActive()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val tintArgb = resolveHyperWindowTintArgb(
        baseColor = MiuixTheme.colorScheme.surfaceContainer,
        blurActive = blurActive,
        isDark = isDark,
        lightAlpha = 0.78f,
        darkAlpha = 0.72f,
    )
    val density = LocalDensity.current
    val containerPx = LocalWindowInfo.current.containerSize
    val topSafePx = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().roundToPx() }
    val bottomSafePx = with(density) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().roundToPx() }
    val marginPx = with(density) { 12.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = true,
            dismissOnBackPress = false,
        ),
    ) {
        val windowAlpha = remember { Animatable(0f) }
        val backProgress = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        var menuSize by remember { mutableStateOf(IntSize.Zero) }

        LaunchedEffect(visible, menuSize != IntSize.Zero) {
            if (visible && menuSize != IntSize.Zero) {
                windowAlpha.animateTo(1f, tween(160))
            } else if (!visible) {
                windowAlpha.animateTo(0f, tween(150))
            }
        }
        PredictiveBackHandler(enabled = visible) { events ->
            try {
                events.collect { backProgress.snapTo(it.progress) }
                onDismiss()
            } catch (cancelled: CancellationException) {
                scope.launch { backProgress.animateTo(0f) }
                throw cancelled
            }
        }

        val view = LocalView.current
        val hostActivity = LocalContext.current.findHostActivity()
        val hostWindow = hostActivity?.window
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window

        ApplyHyperDialogWindowBlur(
            backgroundBlurRadius = 28.dp,
            blurBehindRadius = 0.dp,
            cornerRadius = cornerRadius,
            windowTintArgb = tintArgb,
            dimAmount = 0f,
            enabled = true,
        )

        val placement = remember(anchorInWindow, menuSize, containerPx, topSafePx, bottomSafePx) {
            val w = if (menuSize.width > 0) menuSize.width else with(density) { minWidth.roundToPx() }
            val h = if (menuSize.height > 0) menuSize.height else with(density) { 120.dp.roundToPx() }
            computeAnchoredMenuPositionPx(
                anchorLeftPx = anchorInWindow.left.roundToInt(),
                anchorTopPx = anchorInWindow.top.roundToInt(),
                anchorRightPx = anchorInWindow.right.roundToInt(),
                anchorBottomPx = anchorInWindow.bottom.roundToInt(),
                menuWidthPx = w,
                menuHeightPx = h,
                containerWidthPx = containerPx.width,
                containerHeightPx = containerPx.height,
                marginPx = marginPx,
                topSafePx = topSafePx,
                bottomSafePx = bottomSafePx,
                gapPx = gapPx,
            )
        }
        val currentAlpha = (windowAlpha.value * (1f - 0.25f * backProgress.value)).coerceIn(0f, 1f)

        LaunchedEffect(dialogWindow) {
            dialogWindow?.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        LaunchedEffect(dialogWindow, hostWindow, placement, currentAlpha, visible) {
            val win = dialogWindow ?: return@LaunchedEffect
            val hostLoc = IntArray(2)
            hostWindow?.decorView?.getLocationOnScreen(hostLoc)
            val lp = win.attributes
            val targetGravity = Gravity.TOP or Gravity.START
            val targetX = hostLoc[0] + placement.x
            val targetY = hostLoc[1] + placement.y
            val releaseFlags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            var targetFlags = lp.flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            targetFlags = if (visible) targetFlags and releaseFlags.inv() else targetFlags or releaseFlags
            if (lp.gravity != targetGravity || lp.x != targetX || lp.y != targetY ||
                lp.alpha != currentAlpha || lp.flags != targetFlags
            ) {
                lp.gravity = targetGravity
                lp.x = targetX
                lp.y = targetY
                lp.alpha = currentAlpha
                lp.flags = targetFlags
                win.attributes = lp
            }
        }

        val borderColor = MiuixTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.14f else 0.08f)
        val scale = 1f - 0.08f * backProgress.value
        CompositionLocalProvider(MiuixContentColor provides MiuixTheme.colorScheme.onSurfaceContainer) {
            Column(
                modifier = modifier
                    .onSizeChanged { menuSize = it }
                    .widthIn(min = minWidth, max = maxWidth)
                    .heightIn(max = maxHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(shape)
                    .border(0.5.dp, borderColor, shape)
                    .verticalScroll(rememberScrollState())
                    .padding(PaddingValues(vertical = 6.dp)),
                content = content,
            )
        }
    }
}
