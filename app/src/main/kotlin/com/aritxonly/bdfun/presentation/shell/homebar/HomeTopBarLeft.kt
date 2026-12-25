package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakGlassBackButton

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp


@Composable
internal fun HomeTopBarLeft(
    content: HomeTopBarContent,
    search: HomeTopBarSearch,
    actions: HomeTopBarActions,
    material: HomeTopBarMaterial? = null,
) {
    val searchActive = search.active
    val profile = content.profile
    val onCancelSearch = actions.onCancelSearch
    val onOpenProfile = actions.onOpenProfile
    Crossfade(
        targetState = searchActive,
        animationSpec = tween(durationMillis = 160),
        label = "left-slot",
    ) { searching ->
        if (searching) {
            // 搜索态和设置、收藏页共用当前主题的返回键尺寸。
            TeakGlassBackButton(
                onClick = onCancelSearch,
                revealed = true,
            )
        } else {
            TeakAvatar(
                faceUrl = profile?.face,
                onClick = onOpenProfile,
                size = TeakChromeDefaults.currentTopBarButtonSize,
                recipe = material?.recipe,
                backdrop = material?.backdrop,
            )
        }
    }
}
