package com.aritxonly.bdfun.design

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import java.util.function.Consumer
import kotlin.math.roundToInt

/** HyperOS 4 系统级独立窗口模糊半径解析结果（px）。 */
@Immutable
data class HyperBlurRadii(
    val backgroundBlurRadiusPx: Int,
    val blurBehindRadiusPx: Int,
)

/** 纯函数：根据用户材质开关与系统跨窗口模糊能力解析生效模糊半径。 */
fun resolveHyperBlurRadii(
    enabled: Boolean,
    crossWindowBlurEnabled: Boolean,
    backgroundBlurRadiusPx: Int,
    blurBehindRadiusPx: Int,
): HyperBlurRadii = if (enabled && crossWindowBlurEnabled) {
    HyperBlurRadii(
        backgroundBlurRadiusPx = backgroundBlurRadiusPx.coerceAtLeast(0),
        blurBehindRadiusPx = blurBehindRadiusPx.coerceAtLeast(0),
    )
} else {
    HyperBlurRadii(0, 0)
}

/** 纯函数：开启系统级 WindowBlur 时给容器保留半透明底色，关闭时回退不透明表面色。 */
fun resolveHyperModalContainerColor(
    baseColor: Color,
    blurActive: Boolean,
    isDark: Boolean,
    lightAlpha: Float = 0.80f,
    darkAlpha: Float = 0.74f,
): Color {
    if (!blurActive) return baseColor
    val alpha = (if (isDark) darkAlpha else lightAlpha).coerceIn(0f, 1f)
    return baseColor.copy(alpha = alpha)
}

/** 纯函数：有界浮层窗口的原生圆角背景着色 ARGB。 */
fun resolveHyperWindowTintArgb(
    baseColor: Color,
    blurActive: Boolean,
    isDark: Boolean,
    lightAlpha: Float = 0.78f,
    darkAlpha: Float = 0.72f,
): Int = resolveHyperModalContainerColor(
    baseColor = baseColor,
    blurActive = blurActive,
    isDark = isDark,
    lightAlpha = lightAlpha,
    darkAlpha = darkAlpha,
).toArgb()

/** 纯函数：计算锚定悬浮菜单在宿主坐标系中的安全展开位置（优先下展，空间不足自动翻转到锚点上方）。 */
fun computeAnchoredMenuPositionPx(
    anchorLeftPx: Int,
    anchorTopPx: Int,
    anchorRightPx: Int,
    anchorBottomPx: Int,
    menuWidthPx: Int,
    menuHeightPx: Int,
    containerWidthPx: Int,
    containerHeightPx: Int,
    marginPx: Int,
    topSafePx: Int,
    bottomSafePx: Int,
    gapPx: Int,
): IntOffset {
    val minX = marginPx.coerceAtLeast(0)
    val maxX = (containerWidthPx - menuWidthPx - marginPx).coerceAtLeast(minX)
    val alignEnd = anchorRightPx >= containerWidthPx / 2
    val preferredX = if (alignEnd) anchorRightPx - menuWidthPx else anchorLeftPx
    val x = preferredX.coerceIn(minX, maxX)

    val minY = topSafePx.coerceAtLeast(marginPx)
    val maxY = (containerHeightPx - menuHeightPx - maxOf(marginPx, bottomSafePx)).coerceAtLeast(minY)
    val belowY = anchorBottomPx + gapPx
    val aboveY = anchorTopPx - gapPx - menuHeightPx
    val fitsBelow = belowY + menuHeightPx <= containerHeightPx - maxOf(marginPx, bottomSafePx)
    val preferredY = if (fitsBelow || aboveY < minY) belowY else aboveY
    val y = preferredY.coerceIn(minY, maxY)
    return IntOffset(x, y)
}

/** 实时监听系统跨窗口硬件模糊能力（WindowManager.isCrossWindowBlurEnabled）。 */
@Composable
fun rememberCrossWindowBlurEnabled(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val context = LocalContext.current
    val windowManager = remember(context) {
        runCatching { context.getSystemService(WindowManager::class.java) }.getOrNull()
    }
    var enabled by remember(windowManager) {
        mutableStateOf(
            windowManager?.let { wm -> runCatching { wm.isCrossWindowBlurEnabled }.getOrDefault(false) }
                ?: false,
        )
    }
    DisposableEffect(windowManager, context) {
        if (windowManager == null) return@DisposableEffect onDispose { }
        val listener = Consumer<Boolean> { state -> enabled = state }
        val registered = runCatching {
            windowManager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
            true
        }.getOrDefault(false)
        if (registered) {
            enabled = runCatching { windowManager.isCrossWindowBlurEnabled }.getOrDefault(enabled)
        }
        onDispose {
            if (registered) {
                runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
            }
        }
    }
    return enabled
}

/** 将 HyperOS 4 / Android SurfaceFlinger 硬件模糊参数直接写入独立 Dialog / 浮层 Window。 */
fun applyHyperWindowBlur(
    window: Window,
    backgroundBlurRadiusPx: Int = 0,
    blurBehindRadiusPx: Int = 0,
    cornerRadiusPx: Float = 0f,
    windowTintArgb: Int = android.graphics.Color.TRANSPARENT,
    dimAmount: Float? = null,
    hostWindow: Window? = null,
) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    val bgRadius = backgroundBlurRadiusPx.coerceAtLeast(0)
    val behindRadius = blurBehindRadiusPx.coerceAtLeast(0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching { window.setBackgroundBlurRadius(bgRadius) }
    }
    if (cornerRadiusPx > 0f || windowTintArgb != android.graphics.Color.TRANSPARENT) {
        val drawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerRadiusPx.coerceAtLeast(0f)
            setColor(windowTintArgb)
        }
        window.setBackgroundDrawable(drawable)
    } else {
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
    }

    val lp = window.attributes
    var changed = false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val wantBehind = behindRadius > 0
        val hasBehind = (lp.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0
        if (wantBehind != hasBehind) {
            if (wantBehind) lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            else lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            changed = true
        }
        if (lp.blurBehindRadius != behindRadius) {
            lp.blurBehindRadius = behindRadius
            changed = true
        }
    }
    if (dimAmount != null) {
        val clamped = dimAmount.coerceIn(0f, 1f)
        val targetDim = if (clamped <= 0f) 0f else clamped
        if (clamped <= 0f) {
            if ((lp.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) {
                lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()
                changed = true
            }
        } else {
            if ((lp.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND) == 0) {
                lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
                changed = true
            }
        }
        if (lp.dimAmount != targetDim) {
            lp.dimAmount = targetDim
            changed = true
        }
    }
    if (changed) {
        window.attributes = lp
    }
    if (hostWindow != null) {
        val source = WindowInsetsControllerCompat(hostWindow, hostWindow.decorView)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = source.isAppearanceLightStatusBars
            isAppearanceLightNavigationBars = source.isAppearanceLightNavigationBars
        }
    }
}

/** 在 Dialog 内部自动解析材质开关与跨窗口模糊状态并应用 HyperOS 4 WindowBlur。 */
@Composable
fun ApplyHyperDialogWindowBlur(
    backgroundBlurRadius: Dp = 0.dp,
    blurBehindRadius: Dp = 0.dp,
    cornerRadius: Dp = 0.dp,
    windowTintArgb: Int = android.graphics.Color.TRANSPARENT,
    dimAmount: Float? = null,
    enabled: Boolean = true,
): Boolean {
    val materialEnabled = LocalTeakMaterialSpec.current.blurEnabled && enabled
    val crossWindowEnabled = rememberCrossWindowBlurEnabled()
    val density = LocalDensity.current
    val radii = remember(materialEnabled, crossWindowEnabled, backgroundBlurRadius, blurBehindRadius, density) {
        with(density) {
            resolveHyperBlurRadii(
                enabled = materialEnabled,
                crossWindowBlurEnabled = crossWindowEnabled,
                backgroundBlurRadiusPx = backgroundBlurRadius.toPx().roundToInt(),
                blurBehindRadiusPx = blurBehindRadius.toPx().roundToInt(),
            )
        }
    }
    val view = LocalView.current
    val hostWindow = LocalContext.current.findHostActivity()?.window
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    val cornerPx = with(density) { cornerRadius.toPx() }
    LaunchedEffect(dialogWindow, radii, cornerPx, windowTintArgb, dimAmount, hostWindow) {
        dialogWindow?.let { window ->
            applyHyperWindowBlur(
                window = window,
                backgroundBlurRadiusPx = radii.backgroundBlurRadiusPx,
                blurBehindRadiusPx = radii.blurBehindRadiusPx,
                cornerRadiusPx = cornerPx,
                windowTintArgb = windowTintArgb,
                dimAmount = dimAmount,
                hostWindow = hostWindow,
            )
        }
    }
    return radii.backgroundBlurRadiusPx > 0 || radii.blurBehindRadiusPx > 0
}

tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
