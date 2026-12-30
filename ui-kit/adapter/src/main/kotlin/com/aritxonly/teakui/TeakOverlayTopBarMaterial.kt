@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)

package com.aritxonly.teakui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.chrome.LocalTopBarButtonMaterialProgress
import com.aritxonly.teakui.chrome.LocalTopBarScrollProgress
import com.aritxonly.teakui.chrome.LocalProgressiveTopBarMaterialHosted
import com.aritxonly.teakui.chrome.rememberTopBarEdgeProgress

/** 三个主题都按页面进度渐显顶栏背景。无页面进度时使用渐显起点。 */
fun ThemeMode.topBarMaterialProgress(scrollProgress: Float?): Float? =
    scrollProgress?.coerceIn(0f, 1f)

/** 顶栏背景随滚动渐显，前景玻璃按主题的 [com.aritxonly.teakui.adapter.TopBarRenderer] 策略绘制。 */
@Composable
fun BoxScope.TeakOverlayTopBarMaterial(
    baseColor: Color? = null,
    dark: Boolean? = null,
    fallback: (@Composable BoxScope.() -> Unit)? = null,
    scrollProgress: Float? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val adapter = LocalThemeAdapter.current
    val pageProgress = scrollProgress ?: LocalTopBarScrollProgress.current
    val resolvedProgress = LocalTeakThemeMode.current.topBarMaterialProgress(pageProgress)
    val backgroundProgress = rememberTopBarEdgeProgress(resolvedProgress)
    val toolProgress = if (adapter.toolMaterialFollowsScroll) backgroundProgress else rememberUpdatedState(1f)
    CompositionLocalProvider(LocalTopBarScrollProgress provides pageProgress) {
        with(adapter) {
            this@TeakOverlayTopBarMaterial.OverlayTopBarMaterial(baseColor, dark, fallback ?: {
                if (pageProgress != null && !LocalProgressiveTopBarMaterialHosted.current) {
                    progressiveTopBarLayers().Background(backgroundProgress, Modifier.matchParentSize())
                }
            }) {
                if (LocalProgressiveTopBarMaterialHosted.current ||
                    (resolvedProgress == null && adapter.toolMaterialFollowsScroll)
                ) content() else CompositionLocalProvider(
                    LocalProgressiveTopBarMaterialHosted provides true,
                    LocalTopBarButtonMaterialProgress provides toolProgress,
                ) { content() }
            }
        }
    }
}
