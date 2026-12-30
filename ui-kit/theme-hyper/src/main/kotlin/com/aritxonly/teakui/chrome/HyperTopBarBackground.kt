package com.aritxonly.teakui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun BoxScope.HyperTopBarBackground(classic: Boolean) {
    Box(
        modifier = Modifier
            .matchParentSize()
            .then(
                if (classic) {
                    // 经典顶栏常驻，整条走 Miuix 玻璃模糊；不再画分割线。
                    Modifier.teakClassicBarGlass()
                } else {
                    Modifier.teakProgressiveBarBlur()
                },
            ),
    )
    if (classic) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.62f)),
        )
    }
}
