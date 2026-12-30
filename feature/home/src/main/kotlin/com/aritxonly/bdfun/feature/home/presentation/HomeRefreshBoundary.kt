package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HomeRefreshBoundary(onRefresh: () -> Unit) {
    val color = MiuixTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(
            interactionSource = null,
            indication = null,
            role = Role.Button,
            onClick = onRefresh,
        ),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(MiuixIcons.Symbol.Refresh, color, size = 16.dp)
        Text("刚刚看到这里，点击刷新", color = color, style = MiuixTheme.textStyles.body2)
    }
}
