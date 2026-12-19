package com.aritxonly.bdfun

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults

@Composable
internal fun MainBottomSearchButton(alpha: Float, onClick: () -> Unit) {
    TeakGlassIconButton(
        onClick = onClick,
        size = TeakFloatingTabBarDefaults.CurrentHeight,
        modifier = Modifier.graphicsLayer { this.alpha = alpha },
    ) {
        Icon(
            teakIcons.Search,
            contentDescription = "搜索",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(TeakFloatingTabBarDefaults.DetachedIconSize),
        )
    }
}
