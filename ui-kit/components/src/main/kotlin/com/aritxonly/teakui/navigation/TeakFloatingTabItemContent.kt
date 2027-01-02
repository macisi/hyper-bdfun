package com.aritxonly.teakui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.chrome.LocalReducedMotion
import com.aritxonly.teakui.chrome.TeakMotionTokens

@Composable
internal fun FloatingTabItemContent(
    item: TeakFloatingTabItem,
    selected: Boolean,
    selectedPressProgress: Float,
    contentColor: Color,
    selectedContentColor: Color,
    layout: TeakFloatingTabLayout,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val targetColor = when {
        !item.enabled -> contentColor.copy(alpha = 0.22f)
        selected && selectedContentColor != Color.Unspecified -> selectedContentColor
        else -> contentColor
    }
    val animatedContentColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = TeakMotionTokens.resolveComponentSpec(reducedMotion),
        label = "floating_tab_content_color",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (reducedMotion) 1f else floatingTabSelectedIconScale(selectedPressProgress),
        animationSpec = TeakMotionTokens.resolveMicroSpec(reducedMotion),
        label = "floating_tab_selected_icon_scale",
    )
    val tapBounceScale = rememberTabTapBounceScale(selected = selected, reducedMotion = reducedMotion)
    val combinedIconScale = pressScale * tapBounceScale

    val interactionSource = remember { MutableInteractionSource() }
    val itemModifier = modifier
        .semantics { contentDescription = item.label }
        .selectable(
            selected = selected,
            enabled = item.enabled,
            role = Role.Tab,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    val icon: @Composable () -> Unit = {
        FloatingTabItemIcon(
            item = item,
            selected = selected,
            tint = animatedContentColor,
            iconScale = combinedIconScale,
            reducedMotion = reducedMotion,
        )
    }
    val label: @Composable () -> Unit = {
        FloatingTabItemLabel(item = item, selected = selected, color = animatedContentColor, layout = layout)
    }

    when (layout) {
        TeakFloatingTabLayout.Horizontal -> Row(
            modifier = itemModifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Spacer(modifier = Modifier.width(5.dp))
            label()
        }

        TeakFloatingTabLayout.Stacked -> Column(
            modifier = itemModifier.padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            icon()
            label()
        }
    }
}

@Composable
private fun rememberTabTapBounceScale(selected: Boolean, reducedMotion: Boolean): Float {
    val scale = remember { Animatable(1f) }
    var previouslySelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected, reducedMotion) {
        val becameSelected = !previouslySelected && selected
        previouslySelected = selected
        if (reducedMotion || !becameSelected) {
            if (scale.value != 1f) scale.snapTo(1f)
            return@LaunchedEffect
        }
        scale.animateTo(
            targetValue = 0.88f,
            animationSpec = TeakMotionTokens.microTween(durationMillis = 60),
        )
        scale.animateTo(
            targetValue = 1f,
            animationSpec = TeakMotionTokens.microSpring(visibilityThreshold = 0.001f),
        )
    }
    return scale.value
}

@Composable
private fun FloatingTabItemIcon(
    item: TeakFloatingTabItem,
    selected: Boolean,
    tint: Color,
    iconScale: Float,
    reducedMotion: Boolean,
) {
    Box {
        AnimatedContent(
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
            targetState = selected,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(TeakMotionTokens.reducedFadeTween())
                        .togetherWith(fadeOut(TeakMotionTokens.reducedFadeTween()))
                } else {
                    (fadeIn(TeakMotionTokens.microTween()) + scaleIn(initialScale = 0.88f))
                        .togetherWith(fadeOut(TeakMotionTokens.microTween()) + scaleOut(targetScale = 1.06f))
                }
            },
            label = "floating_tab_icon",
        ) { isSelected ->
            Icon(
                painter = if (isSelected) item.selectedIcon else item.unselectedIcon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(TeakFloatingTabBarDefaults.TabIconSize)
                    .graphicsLayer {
                        val baseScale = item.iconScale.coerceIn(0.75f, 1.25f)
                        scaleX = baseScale
                        scaleY = baseScale
                    },
            )
        }
        Box(Modifier.matchParentSize()) {
            AnimatedFloatingTabBadge(
                label = item.badge,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-3).dp),
            )
        }
    }
}

@Composable
private fun FloatingTabItemLabel(
    item: TeakFloatingTabItem,
    selected: Boolean,
    color: Color,
    layout: TeakFloatingTabLayout,
) {
    Text(
        text = item.label,
        modifier = Modifier.teakDockLabel(layout),
        color = color,
        style = when (layout) {
            TeakFloatingTabLayout.Horizontal -> MaterialTheme.typography.labelMedium
            TeakFloatingTabLayout.Stacked -> MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 11.sp,
            )
        },
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
