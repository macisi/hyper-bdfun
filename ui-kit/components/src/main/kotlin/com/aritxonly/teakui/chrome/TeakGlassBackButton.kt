package com.aritxonly.teakui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.material.TeakGlassRecipes
import top.yukonga.miuix.kmp.basic.Icon
import com.aritxonly.teakui.icons.teakBackIcon

/**
 * 页面级返回键：progress = 0 时只有箭头（无背景），滚出顶部后逐渐露出玻璃底。
 *
 * 按钮组件为 Teak 新写；玻璃背景和 recipe 直接复用 HyperPiliPlus 的玻璃材质实现。
 * 来源记录见 docs/PROVENANCE.md。
 *
 * `revealed` 为 true 时与底栏、顶栏使用同一套 recipe / 同一块 backdrop；
 * [light] = true 时固定使用白色箭头，适用于在独立渲染表面上叠加返回按钮。
 *
 * 必须由采集层之外的覆盖层绘制，否则 backdrop 会与当前页面形成 RenderNode 自引用。
 */
@Composable
fun TeakGlassBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = TeakChromeDefaults.currentTopBarButtonSize,
    revealed: Boolean = true,
    light: Boolean = false,
    /** 自定义箭头颜色（个人主页压在头图上时做黑白渐变用）。 */
    glyphColor: Color? = null,
    flatBackgroundAlpha: Float = 0f,
) {
    val advancedMaterial = LocalTeakMaterialSpec.current
    val recipe = TeakGlassRecipes.floatingNavigation(advancedMaterial.fineTuning)
    val glyph = glyphColor ?: if (light) Color.White else teakGlassGlyphColor()
    // 固定速率淡入/淡出（300ms），与页面滚动速度无关。
    val fallbackReveal = rememberManualProgress(topBarToolMaterialProgress(if (revealed) 1f else 0f), 300f)
    // 经典顶栏常驻，返回键也常驻平面圆底，不随滚动淡入。
    // 顶栏宿主内：alpha 只在绘制阶段读取，避免滚动渐显每帧重组。
    val hostedAlpha = topBarToolScrollState()
    val revealVisible = if (hostedAlpha != null) {
        val visible by remember(hostedAlpha) { derivedStateOf { hostedAlpha.value > 0.01f } }
        visible
    } else {
        fallbackReveal > 0.01f
    }

    Box(modifier = modifier.size(size)) {
        val classic = com.aritxonly.teakui.theme.TeakUiStyle.isClassic
        if (classic) {
            // 经典顶栏：返回键只保留图标，不加任何圆底。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(interactionSource = null, indication = null, onClick = onClick),
            )
        } else if (revealVisible) {
            TeakGlassIconButton(
                onClick = onClick,
                size = size,
                topBarTool = true,
                recipe = recipe,
                backdrop = LocalTeakBackdrop.current,
                materialAlpha = if (hostedAlpha == null) fallbackReveal else 1f,
                materialAlphaProvider = hostedAlpha?.let { state -> { state.value } },
                flatBackgroundAlpha = flatBackgroundAlpha,
            ) {}
        }
        Icon(
            imageVector = teakBackIcon(),
            contentDescription = "返回",
            tint = glyph,
            modifier = Modifier
                .size(TeakChromeDefaults.currentTopBarIconSize)
                .align(Alignment.Center),
        )
        // 透明热区：没有背景时也能点。
        if (!revealVisible) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surfaceContainer.copy(alpha = flatBackgroundAlpha.coerceIn(0f, 1f)), androidx.compose.foundation.shape.CircleShape)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(interactionSource = null, indication = null, onClick = onClick),
            )
        }
    }
}
