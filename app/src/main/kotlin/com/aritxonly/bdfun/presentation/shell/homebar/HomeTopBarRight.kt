package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.bdfun.BrandPink

@Composable
internal fun HomeTopBarRight(
    content: HomeTopBarContent,
    search: HomeTopBarSearch,
    actions: HomeTopBarActions,
    material: HomeTopBarMaterial,
) {
    if (search.active) return
    UnreadBadgeHost(count = content.unreadCount) {
        TeakGlassIconButton(
            topBarTool = true,
            flatBackgroundAlpha = com.aritxonly.teakui.material.TeakGlassDefaults.flatBackgroundAlpha(),
            onClick = actions.onOpenMessages,
            size = TeakChromeDefaults.currentTopBarButtonSize,
            recipe = material.recipe,
            backdrop = material.backdrop,
        ) {
            Icon(
                teakIcons.Messages,
                contentDescription = "消息",
                tint = BrandPink,
                modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize),
            )
        }
    }
}
