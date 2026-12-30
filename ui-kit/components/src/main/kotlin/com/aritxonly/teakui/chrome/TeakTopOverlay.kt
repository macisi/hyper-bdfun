@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.aritxonly.teakui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.material.TeakGlassRecipes

/** 顶部玻璃按钮共享的“是否已露出玻璃底”状态。 */

/**
 * 页面顶部 overlay 的统一布局。
 *
 * 左边默认是返回键，也可以放别的引导内容；右边放操作按钮；中间可放标题/筛选。
 * 所有内容都在 backdrop 采集层之外，玻璃按钮可以安全采样页面背景。
 */
@Composable
fun TeakTopOverlay(
    revealed: Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    light: Boolean = false,
    /** 覆盖返回键箭头颜色；null 时沿用原来的主题色。 */
    glyphColor: Color? = null,
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
    center: @Composable BoxScope.() -> Unit = {},
) {
    CompositionLocalProvider(LocalTeakTopOverlayRevealed provides revealed) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .height(TeakChromeDefaults.TopOverlayHeight)
                .padding(
                    horizontal = TeakChromeDefaults.TopOverlayHorizontalPadding,
                    vertical = TeakChromeDefaults.TopOverlayVerticalPadding,
                ),
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                horizontalArrangement = Arrangement.spacedBy(TeakChromeDefaults.TopOverlayItemSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    TeakGlassBackButton(
                        onClick = onBack,
                        revealed = revealed,
                        light = light,
                        glyphColor = glyphColor,
                    )
                }
                leading()
            }
            Box(modifier = Modifier.align(Alignment.Center)) {
                center()
            }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(TeakChromeDefaults.TopOverlayItemSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                trailing()
            }
        }
    }
}

/**
 * 顶部通用玻璃圆钮：与返回键同一套 300ms 渐显。
 * 必须放在 [TeakTopOverlay] 的 leading/trailing 里使用。
 */
@Composable
fun TeakTopGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (com.aritxonly.teakui.LocalTeakThemeMode.current == com.aritxonly.teakui.ThemeMode.Origin) {
        val lens = if (LocalJoinedTools.current) Modifier else topBarToolMaterial()
        Box(modifier.size(TeakChromeDefaults.currentTopBarButtonSize).then(lens).clickable(
            interactionSource = null, indication = null, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick,
        ),
            contentAlignment = Alignment.Center) {
            Box(Modifier.size(TeakChromeDefaults.currentTopBarIconSize), contentAlignment = Alignment.Center, content = content)
        }
        return
    }
    val revealed = LocalTeakTopOverlayRevealed.current
    val advancedMaterial = LocalTeakMaterialSpec.current
    val recipe = remember(advancedMaterial) {
        TeakGlassRecipes.floatingNavigation(advancedMaterial.fineTuning)
    }
    val fallbackReveal = rememberManualProgress(topBarToolMaterialProgress(if (revealed) 1f else 0f), 300f)
    val hostedAlpha = topBarToolScrollState()
    val revealVisible = if (hostedAlpha != null) {
        val visible by remember(hostedAlpha) { derivedStateOf { hostedAlpha.value > 0.01f } }
        visible
    } else {
        fallbackReveal > 0.01f
    }

    val buttonSize = TeakChromeDefaults.TopBarButtonSize
    Box(modifier = modifier.size(buttonSize)) {
        val classic = com.aritxonly.teakui.theme.TeakUiStyle.isClassic
        if (classic) {
            // 经典顶栏动作只保留图标，不加圆底。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(interactionSource = null, indication = null, onClick = onClick),
            )
        } else if (revealVisible) {
            TeakGlassIconButton(
                onClick = onClick,
                size = buttonSize,
                recipe = recipe,
                backdrop = LocalTeakBackdrop.current,
                materialAlpha = if (hostedAlpha == null) fallbackReveal else 1f,
                materialAlphaProvider = hostedAlpha?.let { state -> { state.value } },
            ) {}
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(interactionSource = null, indication = null, onClick = onClick),
            )
        }
        Box(
            modifier = Modifier.align(Alignment.Center),
            content = content,
        )
    }
}
