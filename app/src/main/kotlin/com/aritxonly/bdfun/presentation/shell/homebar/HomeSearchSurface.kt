package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import com.kyant.shapes.Capsule

private val SearchCapsuleShape = Capsule()

@Composable
internal fun androidx.compose.foundation.layout.RowScope.HomeSearchSurface(
    search: HomeTopBarSearch,
    actions: HomeTopBarActions,
    material: HomeTopBarMaterial,
) {
    val wide = material.wide
    val searchWidth = material.searchWidth
    val searchActive = search.active
    val searchInteraction = material.searchInteraction
    val onSearch = actions.onSearch
    val recipe = material.recipe
    val backdrop = material.backdrop
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    // 搜索框高度跟返回键玻璃圆面直径一致：返回键多大，胶囊就多高，并排时上下边对齐。
    val searchHeight = TeakChromeDefaults.currentTopBarButtonSize
    TeakGlassSurface(
        modifier = Modifier
            .then(if (wide) Modifier.width(searchWidth) else Modifier.weight(1f))
            .height(searchHeight)
            .systemMaterial()
            .then(
                if (!searchActive) Modifier.clickable(
                    interactionSource = searchInteraction,
                    indication = null,
                    onClick = onSearch,
                ) else Modifier,
            ),
        shape = SearchCapsuleShape,
        neutralChrome = true,
        flatBackgroundAlpha = com.aritxonly.teakui.material.TeakGlassDefaults.flatBackgroundAlpha(),
        recipe = recipe,
        backdrop = backdrop,
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(neoFloatingGlassVeil(isDark)),
            contentAlignment = Alignment.CenterStart,
        ) {
            HomeSearchContents(search, actions, material)
        }
    }
}
