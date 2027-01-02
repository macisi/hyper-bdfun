package com.aritxonly.bdfun.design

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Ok

val LocalFollowMenu = staticCompositionLocalOf<(@Composable (mid: Long, followed: Boolean, toggle: () -> Unit) -> () -> Unit)?> { null }

@Composable
fun FollowChip(followed: Boolean, surface: Color, accent: Color, secondary: Color,
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    label: String = if (followed) "已关注" else "关注", showIcon: Boolean = !followed,
    iconOnly: Boolean = false, mid: Long = 0L,
) {
    val longPress = if (mid > 0L) LocalFollowMenu.current?.invoke(mid, followed, onClick) else null
    val onAccent = if (accent.luminance() > 0.5f) BdFunPalette.DarkInk else Color.White
    if (iconOnly) {
        Box(
            modifier = modifier
                .size(30.dp)
                .combinedClickable(
                    interactionSource = null,
                    indication = null,
                    enabled = enabled,
                    onLongClick = longPress,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (followed) surface else accent),
                contentAlignment = Alignment.Center,
            ) {
                AppGlyph(
                    if (followed) MiuixIcons.Symbol.Ok else MiuixIcons.Symbol.Add,
                    if (followed) secondary else onAccent,
                    size = 12.dp,
                    contentDescription = if (followed) "已关注" else "关注",
                )
            }
        }
        return
    }
    val iconSize = with(LocalDensity.current) { 12.sp.toDp() }
    Row(
        modifier
            .heightIn(min = 28.dp)
            .clip(Capsule())
            .background(if (followed) surface else accent)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                onLongClick = longPress,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (showIcon) {
            AppGlyph(teakIcons.Add, onAccent, size = iconSize)
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = label,
            color = if (followed) secondary else onAccent,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            softWrap = false,
        )
    }
}
