package com.aritxonly.teakui.modal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.aritxonly.teakui.PresetButtonColors
import com.aritxonly.teakui.material.HyperSegmentCapsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun OriginButtonSurface(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, primary: Boolean,
    destructive: Boolean, colors: PresetButtonColors? = null, content: @Composable RowScope.() -> Unit) {
    val theme = MiuixTheme.colorScheme
    val filled = primary && !destructive
    val fill = colors?.containerColor ?: if (filled) theme.primary else theme.onSurface.copy(alpha = .075f)
    val ink = colors?.contentColor ?: when {
        destructive -> Color(0xFFE43D43)
        filled -> theme.onPrimary
        else -> theme.onSurface
    }
    Row(modifier.alpha(if (enabled) 1f else .42f).clip(HyperSegmentCapsule).background(fill)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalContentColor provides ink, top.yukonga.miuix.kmp.theme.LocalContentColor provides ink) {
            ProvideTextStyle(TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)) { content() }
        }
    }
}
