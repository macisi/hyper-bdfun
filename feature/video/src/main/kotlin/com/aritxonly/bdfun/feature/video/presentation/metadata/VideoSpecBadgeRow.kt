package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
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
    val goldBg = if (dark) Color(0xFFF59E0B).copy(alpha = 0.14f) else Color(0xFFD97706).copy(alpha = 0.10f)
    val goldText = if (dark) Color(0xFFFCD34D).copy(alpha = 0.90f) else Color(0xFF92400E)
    val neutralBg = colors.onBackground.copy(alpha = if (dark) 0.08f else 0.055f)
    val (bg, textColor) = when (badge.tone) {
        VideoSpecBadgeTone.Gold -> goldBg to goldText
        VideoSpecBadgeTone.Accent,
        VideoSpecBadgeTone.Neutral,
        -> neutralBg to colors.onBackgroundVariant
    }
    val shape = HyperCornerShape(6.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = badge.label,
            color = textColor,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            fontWeight = if (badge.tone == VideoSpecBadgeTone.Gold) FontWeight.SemiBold else FontWeight.Medium,
            letterSpacing = 0.2.sp,
            maxLines = 1,
        )
    }
}
