package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.teakui.chrome.LocalReducedMotion
import com.aritxonly.teakui.chrome.TeakMotionTokens
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.tabularNumbers
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val QuickActionIconBaseShape = RoundedCornerShape(14.dp)

@Composable
internal fun MineQuickActions(cardShape: Shape, navigation: MineNavigation) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surfaceContainer)
            .padding(vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickAction("离线缓存", teakIcons.Download, Modifier.weight(1f), onClick = navigation.onOpenCache)
        QuickAction("历史记录", teakIcons.Recent, Modifier.weight(1f), onClick = navigation.onOpenHistory)
        QuickAction("我的收藏", teakIcons.Favorites, Modifier.weight(1f), onClick = navigation.onOpenLibrary)
        QuickAction("稍后再看", teakIcons.Playlist, Modifier.weight(1f), onClick = navigation.onOpenWatchLater)
    }
}

@Composable
internal fun StatCell(label: String, value: Long, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = formatCount(value),
            color = colors.onBackground,
            style = LocalTextStyle.current.tabularNumbers(),
            fontSize = 20.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(text = label, color = colors.onBackgroundVariant, fontSize = 11.sp)
    }
}

@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val tokens = LocalBdFunTokens.current
    val reducedMotion = LocalReducedMotion.current
    val haptics = rememberTeakHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.90f else 1f,
        animationSpec = if (pressed) {
            TeakMotionTokens.microTween(durationMillis = 80)
        } else {
            TeakMotionTokens.resolveMicroSpec(reducedMotion)
        },
        label = "mine_quick_action_scale",
    )
    val pressSinkY by animateDpAsState(
        targetValue = if (pressed && !reducedMotion) 1.5.dp else 0.dp,
        animationSpec = if (pressed) {
            TeakMotionTokens.microTween(durationMillis = 80)
        } else {
            TeakMotionTokens.resolveMicroSpec(reducedMotion)
        },
        label = "mine_quick_action_sink",
    )
    Column(
        modifier = modifier
            .clickable(interactionSource = interactionSource, indication = null) {
                haptics.tap()
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = pressSinkY.toPx()
                }
                .clip(QuickActionIconBaseShape)
                .background(tokens.brandContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = tokens.brandCore,
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(text = label, color = tokens.neutrals.textPrimary, fontSize = 11.5.sp)
    }
}

@Composable
internal fun MineRow(
    text: String,
    color: Color? = null,
    trailingText: String = "",
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = color ?: colors.onBackground,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trailingText.isNotEmpty()) {
                Text(text = trailingText, color = colors.outline, fontSize = 12.sp)
                Spacer(Modifier.width(4.dp))
            }
            AppGlyph(teakIcons.ArrowRight, colors.outline, size = 12.dp)
        }
    }
}
