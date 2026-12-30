// Migrated from Deadliner 3b561656 working tree; see docs/deadliner-modal-migration.md.
package com.aritxonly.teakui.modal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import com.aritxonly.teakui.modal.sheet.ScaffoldSheetMaxWidth
import com.aritxonly.teakui.modal.sheet.OriginSheetTopRadius
import com.aritxonly.teakui.modal.sheet.sheetBottomCornerRadius
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.geometry.Rect
import com.aritxonly.teakui.modal.sheet.LocalSheetExpansionProgress
import com.aritxonly.teakui.modal.sheet.SheetExpansionMotion
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.material.TeakModalKind
import com.aritxonly.teakui.material.TeakGlassRecipes
import com.aritxonly.teakui.chrome.LocalTopBarScrollProgress
import com.aritxonly.teakui.chrome.LocalTopBarButtonMaterialProgress
import com.aritxonly.teakui.chrome.LocalProgressiveTopBarMaterialHosted
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.modal.sheet.ScaffoldSheetOverlay
import com.aritxonly.teakui.modal.sheet.LocalSheetHeaderDragModifier
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.material3.LocalContentColor as MaterialContentColor
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

/**
 * Page-scoped glass sheet with a fixed-height Scaffold and fading content beneath its header.
 * Pass [content]'s padding to LazyColumn.contentPadding, or inside a verticalScroll modifier,
 * so scrolling content can travel beneath the header. The overlay owns IME/drag handling;
 * the inner Scaffold owns navigation-bar padding and reserves no status-bar space.
 */
@Composable
fun MiuixBottomSheet(
    show: Boolean,
    title: String? = null,
    onDismissRequest: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    startAction: @Composable (() -> Unit)? = null,
    endAction: @Composable (() -> Unit)? = null,
    allowDismiss: Boolean = true,
    sheetHeight: SheetHeight = SheetHeight.MEDIUM,
    /** 可选高度上限：视频页用播放器下边界压住 sheet，避免浮层盖住半屏画面。 */
    maxBodyHeight: Dp? = null,
    enterFrom: Rect? = null,
    bottomBar: @Composable () -> Unit = {},
    headerContent: @Composable () -> Unit = {},
    sampleContentForBottomBar: Boolean = false,
    contentFadeHeight: Dp = 24.dp,
    content: @Composable (PaddingValues) -> Unit,
) {
    val advancedMaterial = LocalTeakMaterialSpec.current
    val contentColor = MiuixTheme.colorScheme.onSurface
    val pageBackdrop = LocalTeakBackdrop.current
        ?: LocalAdvancedMaterialDialogBlurHostState.current?.modalBackdrop
    val systemTop = maxOf(WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        WindowInsets.captionBar.asPaddingValues().calculateTopPadding())
    val naturalHeight = sheetHeight.bodyHeight(LocalWindowInfo.current.containerDpSize.height, systemTop)
    val maxAvailableHeight = (LocalWindowInfo.current.containerDpSize.height -
        sheetHeight.topInset(systemTop) - 8.dp).coerceAtLeast(0.dp)
    val bodyHeight = resolveSheetBodyHeight(naturalHeight, maxBodyHeight, maxAvailableHeight)
    val origin = com.aritxonly.teakui.LocalTeakThemeMode.current == com.aritxonly.teakui.ThemeMode.Origin
    val bottomRadius = sheetBottomCornerRadius(
        LocalWindowInfo.current.containerDpSize.width, ScaffoldSheetMaxWidth, origin,
    )
    val shape = if (origin) com.aritxonly.teakui.chrome.TeakContinuousCornerShape(OriginSheetTopRadius, bottomRadius) else RoundedCornerShape(
        topStart = 36.dp, topEnd = 36.dp, bottomStart = bottomRadius, bottomEnd = bottomRadius,
    )
    val surface = rememberMiuixModalSurface(
        kind = TeakModalKind.BottomSheet,
        shape = shape,
        recipe = TeakGlassRecipes.bottomSheet(advancedMaterial.fineTuning),
    )

    ScaffoldSheetOverlay(
        show = show,
        modifier = modifier.then(surface.modifier).then(if (origin) Modifier.clip(shape) else Modifier),
        backgroundColor = surface.backgroundColor,
        topInset = sheetHeight.topInset(systemTop),
        enterFrom = enterFrom,
        allowDismiss = allowDismiss,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
    ) {
        val bottomBackdrop = if (sampleContentForBottomBar && advancedMaterial.enabled) {
            rememberLayerBackdrop { drawContent() }
        } else null
        CompositionLocalProvider(
            com.aritxonly.teakui.LocalTeakFieldInSection provides false,
            LocalTopBarScrollProgress provides null,
            LocalTopBarButtonMaterialProgress provides remember { mutableStateOf(0f) },
            LocalTeakBackdrop provides null,
        ) {
            val expansion = LocalSheetExpansionProgress.current
            Scaffold(
                modifier = Modifier.fillMaxWidth().height(bodyHeight).graphicsLayer {
                    alpha = SheetExpansionMotion.contentAlpha(expansion.value)
                    translationY = 12.dp.toPx() * (1f - expansion.value.coerceIn(0f, 1f))
                },
                containerColor = Color.Transparent,
                contentColor = contentColor,
                contentWindowInsets = WindowInsets.navigationBars,
                bottomBar = {
                    CompositionLocalProvider(LocalTeakBackdrop provides (bottomBackdrop ?: pageBackdrop)) {
                        bottomBar()
                    }
                },
                topBar = {
                    // Sheet actions use ordinary buttons, independent of page glass hosting.
                    CompositionLocalProvider(
                        LocalProgressiveTopBarMaterialHosted provides false,
                        // There is no outer glass/press host here; each action owns its feedback.
                    ) {
                        // Supply both locals inside the popup/Scaffold Surface, which can replace
                        // inherited content colors when its container is transparent.
                        CompositionLocalProvider(
                            MaterialContentColor provides contentColor,
                            MiuixContentColor provides contentColor,
                        ) {
                            Column(Modifier.fillMaxWidth().then(LocalSheetHeaderDragModifier.current)) {
                                SheetTitleRow(
                                    title = title.orEmpty(),
                                    startAction = startAction ?: if (origin && allowDismiss) {
                                        { OriginSheetBack(onDismissRequest) }
                                    } else null,
                                    endAction = endAction, leadingTitle = origin,
                                    modifier = Modifier.fillMaxWidth()
                                        .height(56.dp)
                                        .pointerInput(Unit) {
                                            // Masked rows beneath the title must not receive header taps.
                                            detectTapGestures { }
                                        }
                                        .padding(horizontal = 20.dp),
                                )
                                headerContent()
                            }
                        }
                    }
                },
            ) { padding ->
                val layoutDirection = LocalLayoutDirection.current
                Box(
                    modifier = Modifier.fillMaxSize()
                        .then(if (bottomBackdrop != null) Modifier.layerBackdrop(bottomBackdrop) else Modifier)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithCache {
                            // Mask the content itself, including card backgrounds, rather than
                            // drawing another sampled/tinted surface over the sheet.
                            val start = padding.calculateTopPadding().toPx()
                            val mask = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.White),
                                startY = start,
                                endY = start + contentFadeHeight.toPx(),
                            )
                            onDrawWithContent {
                                drawContent()
                                drawRect(mask, blendMode = BlendMode.DstIn)
                            }
                        },
                ) {
                    CompositionLocalProvider(
                        MaterialContentColor provides contentColor,
                        MiuixContentColor provides contentColor,
                        LocalSheetFormContainers provides true,
                        LocalTeakBackdrop provides null,
                    ) {
                        // Keep the first item outside the fade at rest; only scrolling content
                        // enters it. Preserve the Scaffold's directional/system-bar padding.
                        content(PaddingValues(
                            start = padding.calculateStartPadding(layoutDirection),
                            top = padding.calculateTopPadding() + contentFadeHeight,
                            end = padding.calculateEndPadding(layoutDirection),
                            bottom = padding.calculateBottomPadding(),
                        ))
                    }
                }
            }
        }
    }
}
