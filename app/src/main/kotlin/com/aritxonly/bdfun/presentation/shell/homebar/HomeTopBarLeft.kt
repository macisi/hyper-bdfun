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
            // 搜索落地页保持无底色纯返回箭头（对齐系统设置/时钟），展开结果列表时再渐显玻璃圆底。
            TeakGlassBackButton(
                onClick = onCancelSearch,
                revealed = search.resultsVisible,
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
