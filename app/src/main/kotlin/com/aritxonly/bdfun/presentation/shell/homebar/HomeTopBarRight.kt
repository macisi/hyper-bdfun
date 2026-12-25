package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import com.aritxonly.teakui.material.TeakGlassIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HomeTopBarRight(
    content: HomeTopBarContent,
    search: HomeTopBarSearch,
    actions: HomeTopBarActions,
    material: HomeTopBarMaterial,
) {
    if (search.active) return
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    UnreadBadgeHost(count = content.unreadCount) {
        TeakGlassIconButton(
            topBarTool = true,
            flatBackgroundAlpha = com.aritxonly.teakui.material.TeakGlassDefaults.flatBackgroundAlpha(),
            onClick = actions.onOpenMessages,
            size = TeakChromeDefaults.currentTopBarButtonSize,
            recipe = material.recipe,
            backdrop = material.backdrop,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(neoFloatingGlassVeil(isDark)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    teakIcons.Messages,
                    contentDescription = "消息",
                    tint = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize),
                )
            }
        }
    }
}
