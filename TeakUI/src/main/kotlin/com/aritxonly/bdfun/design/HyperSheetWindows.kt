package com.aritxonly.bdfun.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor as MaterialContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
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
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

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
    content: @Composable (PaddingValues) -> Unit,
) {
    if (LocalTeakThemeMode.current != ThemeMode.Hyper || TeakUiStyle.isClassic) {
        MiuixBottomSheet(
            show = show,
            title = title,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
            modifier = modifier,
            startAction = startAction,
            endAction = endAction,
            allowDismiss = allowDismiss,
            sheetHeight = sheetHeight,
            maxBodyHeight = maxBodyHeight,
            enterFrom = enterFrom,
            bottomBar = bottomBar,
            headerContent = headerContent,
            sampleContentForBottomBar = sampleContentForBottomBar,
            contentFadeHeight = contentFadeHeight,
            content = content,
        )
        return
    }
    val systemTop = maxOf(
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        WindowInsets.captionBar.asPaddingValues().calculateTopPadding(),
    )
    val windowHeight = LocalWindowInfo.current.containerDpSize.height
    val bodyHeight = resolveHyperSheetBodyHeight(sheetHeight, windowHeight, systemTop, maxBodyHeight)
    val hasHeaderRow = title != null || startAction != null || endAction != null
    val headerAllowance = if (hasHeaderRow) 78.dp else 22.dp
    val innerHeight = (bodyHeight - headerAllowance).coerceAtLeast(160.dp)

    val blurActive = rememberHyperModalBlurActive()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val modalBg = resolveHyperModalContainerColor(
        baseColor = MiuixTheme.colorScheme.surfaceContainer,
        blurActive = blurActive,
        isDark = isDark,
        lightAlpha = 0.80f,
        darkAlpha = 0.74f,
    )
    val targetBehind = if (show) {
        if (maxBodyHeight != null) 12.dp else 26.dp
    } else 0.dp
    val animatedBehind = animateDpAsState(targetBehind, tween(180)).value
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val contentColor = MiuixTheme.colorScheme.onSurface

    WindowBottomSheet(
        show = show,
        modifier = modifier,
        title = title,
        startAction = startAction,
        endAction = endAction,
        backgroundColor = modalBg,
        enableWindowDim = maxBodyHeight == null,
        cornerRadius = 32.dp,
        sheetMaxWidth = 560.dp,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        outsideMargin = DpSize(0.dp, 0.dp),
        insideMargin = DpSize(0.dp, 0.dp),
        allowDismiss = allowDismiss,
    ) {
        ApplyHyperDialogWindowBlur(blurBehindRadius = animatedBehind)
        CompositionLocalProvider(
            MaterialContentColor provides contentColor,
            MiuixContentColor provides contentColor,
        ) {
            Column(modifier = Modifier.fillMaxWidth().height(innerHeight)) {
                headerContent()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .hyperTopContentFade(contentFadeHeight),
                ) {
                    content(PaddingValues(top = contentFadeHeight, bottom = navBottom))
                }
                bottomBar()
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
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalTeakThemeMode.current != ThemeMode.Hyper || TeakUiStyle.isClassic) {
        TeakActionSheet(
            visible = visible,
            onDismiss = onDismiss,
            title = title,
            allowDismiss = allowDismiss,
            maxBodyHeight = maxBodyHeight,
            content = content,
        )
        return
    }
    HyperWindowBottomSheet(
        show = visible,
        title = title ?: "操作",
        onDismissRequest = onDismiss,
        allowDismiss = allowDismiss,
        maxBodyHeight = maxBodyHeight,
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
                .padding(bottom = 24.dp),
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
    if (LocalTeakThemeMode.current != ThemeMode.Hyper || TeakUiStyle.isClassic) {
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
