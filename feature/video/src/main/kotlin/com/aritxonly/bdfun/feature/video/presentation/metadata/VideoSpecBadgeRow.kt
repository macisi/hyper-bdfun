package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.application.VideoSpecBadge
import com.aritxonly.bdfun.core.application.VideoSpecBadgeTone
import com.aritxonly.bdfun.design.HyperCornerShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoSpecBadgeRow(
    badges: List<VideoSpecBadge>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (badges.isEmpty()) return
    val colors = MiuixTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badges.forEach { badge ->
            SpecBadgePill(badge = badge, dark = dark)
        }
    }
}

@Composable
private fun SpecBadgePill(
    badge: VideoSpecBadge,
    dark: Boolean,
) {
    val colors = MiuixTheme.colorScheme
    val goldText = if (dark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val goldBg = if (dark) Color(0xFFF59E0B).copy(alpha = 0.16f) else Color(0xFFF59E0B).copy(alpha = 0.12f)
    val goldBorder = if (dark) Color(0xFFFBBF24).copy(alpha = 0.42f) else Color(0xFFD97706).copy(alpha = 0.36f)
    val (bg, border, textColor) = when (badge.tone) {
        VideoSpecBadgeTone.Gold -> Triple(goldBg, goldBorder, goldText)
        VideoSpecBadgeTone.Accent -> Triple(
            colors.primary.copy(alpha = 0.12f),
            colors.primary.copy(alpha = 0.34f),
            colors.primary,
        )
        VideoSpecBadgeTone.Neutral -> Triple(
            colors.onBackground.copy(alpha = 0.06f),
            colors.onBackground.copy(alpha = 0.14f),
            colors.onBackgroundVariant,
        )
    }
    val shape = HyperCornerShape(6.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(0.6.dp, border, shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = badge.label,
            color = textColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
            maxLines = 1,
        )
    }
}
