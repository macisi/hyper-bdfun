package com.aritxonly.bdfun.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.material.TeakGlassDefaults
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ChannelCapsuleShape = Capsule()

internal fun neoFloatingGlassVeil(isDark: Boolean): Color =
    if (isDark) Color(0x6B1C1C1E) else Color(0x8AFFFFFF)

@Composable
internal fun NeoHomeChannelStrip(
    tabs: HomeTopBarTabs,
    material: HomeTopBarMaterial,
    modifier: Modifier = Modifier,
) {
    NeoGlassChannelCapsule(
        options = tabs.options,
        selected = tabs.selected,
        onSelect = tabs.onSelect,
        recipe = material.recipe,
        backdrop = material.backdrop,
        modifier = modifier,
    )
}

@Composable
internal fun NeoGlassChannelCapsule(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    recipe: com.aritxonly.teakui.material.GlassMaterialRecipe,
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
    modifier: Modifier = Modifier,
    itemHorizontalPadding: androidx.compose.ui.unit.Dp = 11.dp,
) {
    val selectedIndex = selected.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    TeakGlassSurface(
        modifier = modifier.height(TeakChromeDefaults.currentTopBarButtonSize).systemMaterial(),
        shape = ChannelCapsuleShape,
        neutralChrome = true,
        flatBackgroundAlpha = TeakGlassDefaults.flatBackgroundAlpha(),
        recipe = recipe,
        backdrop = backdrop,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .background(neoFloatingGlassVeil(isDark))
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, label ->
                NeoChannelPillItem(
                    label = label,
                    selected = index == selectedIndex,
                    horizontalPadding = itemHorizontalPadding,
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

@Composable
private fun NeoChannelPillItem(
    label: String,
    selected: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val pillColor by animateColorAsState(
        targetValue = if (selected) {
            if (isDark) Color(0x28FFFFFF) else Color(0x14000000)
        } else Color.Transparent,
        animationSpec = tween(180),
        label = "channel_pill_bg",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.onBackground else colors.onBackground.copy(alpha = 0.62f),
        animationSpec = tween(180),
        label = "channel_pill_color",
    )
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clip(ChannelCapsuleShape)
            .background(pillColor)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}
