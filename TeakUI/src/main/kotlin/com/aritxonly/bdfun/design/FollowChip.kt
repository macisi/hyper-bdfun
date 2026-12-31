package com.aritxonly.bdfun.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

@Composable
fun FollowChip(followed: Boolean, surface: Color, accent: Color, secondary: Color,
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    label: String = if (followed) "已关注" else "关注", showIcon: Boolean = !followed,
) {
    val onAccent = if (accent.luminance() > 0.5f) BdFunPalette.InkLight else Color.White
    val iconSize = with(LocalDensity.current) { 12.sp.toDp() }
    Row(
        modifier
            .heightIn(min = 28.dp)
            .clip(Capsule())
            .background(if (followed) surface else accent)
            .clickable(interactionSource = null, indication = null, enabled = enabled, onClick = onClick)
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
