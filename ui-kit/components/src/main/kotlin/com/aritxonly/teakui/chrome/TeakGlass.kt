package com.aritxonly.teakui.chrome

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import com.aritxonly.teakui.material.hyperInlineGlassShadow
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.consumeSystemMaterial
import com.aritxonly.teakui.requestsInteractiveSystemMaterial
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 页内玻璃控件（返回键 / 搜索条 / 消息键通用）。
 *
 * Hyper 在页内直接绘制渐变、描边与投影，避免控件读取包含自身的录制层。
 * Color 跟随当前采样源使用 COUI 材质与阴影，可点击时启用其按压形变。
 */
@Composable
@OptIn(ThemeImplementation::class)
fun TeakGlass(
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    onClick: (() -> Unit)? = null,
    elevation: Dp = 6.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val adapter = com.aritxonly.teakui.adapter.LocalThemeAdapter.current
    val interactive = onClick != null || modifier.requestsInteractiveSystemMaterial()
    // 页内控件可位于采集层本身，仅使用宿主明确注册给浮层的源。
    val source = rememberPageMaterialSource(com.aritxonly.teakui.material.LocalSystemGlassBackdrop.current)
    val optics = adapter.glassSurface(shape, source, tint = null, neutral = true, panel = false) {
        hyperGlassSurface(shape, elevation, interaction, onClick != null)
    }
    val surface = if (LocalTeakThemeMode.current == ThemeMode.Origin) {
        val feedback = if (interactive) adapter.systemMaterialInteraction() else Modifier
        feedback.then(adapter.systemMaterialShadow(shape, 1f, null)).then(optics)
    } else optics
    Box(
        modifier = modifier.consumeSystemMaterial(motionEnabled = false).then(surface).then(
            if (onClick != null) Modifier.clickable(
                interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick,
            ) else Modifier,
        ),
        content = content,
    )
}

@Composable
private fun hyperGlassSurface(
    shape: Shape, elevation: Dp, interaction: MutableInteractionSource, enabled: Boolean,
): Modifier {
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "teak_glass_press",
    )

    // 玻璃体：上亮下略灰的竖向渐变，白底上也能看出"有厚度"，不是一块死白
    val fill = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xF233353C), Color(0xEB1B1C21)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFAFFFFFF), Color(0xE6E9ECF1)))
    }
    // 描边：上缘高光 → 下缘略深，形成玻璃边缘的那道亮/暗线
    val rim = if (isDark) {
        Brush.verticalGradient(listOf(Color(0x47FFFFFF), Color(0x0DFFFFFF)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0x80AEB4BF)))
    }

    return Modifier.graphicsLayer {
        scaleX = pressScale
        scaleY = pressScale
    }.hyperInlineGlassShadow(shape, elevation)
        .clip(shape).background(fill).border(width = 1.dp, brush = rim, shape = shape)
}

/** 玻璃控件里的图标色：浅色近黑、深色近白，与底栏图标同源。 */
@Composable
fun teakGlassGlyphColor(): Color {
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    return if (isDark) Color(0xFFF2F3F5) else Color(0xFF1B1C1F)
}
