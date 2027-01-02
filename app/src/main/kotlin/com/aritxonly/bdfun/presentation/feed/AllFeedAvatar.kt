package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.bdfun.design.contrastOnAccent
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.material.diffuseBrandGlow
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 头像排最左边的「全部动态」：斜向光感渐变圆 + 同色系弥散光晕 + 四宫格图标，尺寸和 UP 头像一致。
 *
 * 选中环由头像行共用的 [FeedAvatarRingOverlay] 统一绘制，这里不再自己画一圈。
 */
@Composable
internal fun AllFeedAvatar(
    avatarModifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val tokens = LocalBdFunTokens.current
    val gradient = Brush.linearGradient(
        colors = listOf(tokens.brandGradientStart, tokens.brandGradientMid, tokens.brandGradientEnd),
        start = Offset.Zero,
        end = Offset.Infinite,
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(56.dp)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .then(avatarModifier)
                .diffuseBrandGlow(
                    glowColor = tokens.brandGlow,
                    shape = CircleShape,
                    tightRadius = 8.dp,
                    wideRadius = 20.dp,
                    yOffset = 3.dp,
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(gradient),
                contentAlignment = Alignment.Center,
            ) {
                AppGlyph(teakIcons.All, contrastOnAccent(tokens.brandGradientMid), size = 20.dp)
                FeedAvatarHighlight()
            }
        }
        Text(
            text = "全部动态",
            color = colors.onBackgroundVariant,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            // 和 UP 名称同一条淡出：UP 页往下划时整行名字一起收掉。
            modifier = Modifier
                .padding(top = 3.dp)
                .feedAvatarLabelFade(LocalFeedAvatarScrollProgress.current),
        )
    }
}
