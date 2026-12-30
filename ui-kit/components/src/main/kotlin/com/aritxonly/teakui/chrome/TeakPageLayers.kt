@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)

package com.aritxonly.teakui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aritxonly.teakui.TeakOverlayTopBarMaterial
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import top.yukonga.miuix.kmp.blur.Backdrop

/** 保留页面原有的布局、手势和转场，各主题为浮层注册本页的采样源。 */
@Composable
fun TeakRootLayerPage(modifier: Modifier = Modifier, backdrop: Backdrop?, content: @Composable BoxScope.() -> Unit) {
    val source = rememberPageMaterialSource(backdrop)
    LocalThemeAdapter.current.ProvidePageMaterial(source, LocalTeakMaterialSpec.current.textureBlurEnabled) {
        Box(modifier, content = content)
    }
}

/** 主题可以增加自己的录层；后续图层复用正文的显示列表。 */
@Composable
fun Modifier.teakPageCapture(): Modifier = LocalThemeAdapter.current.capturePageMaterial(this)

@Composable
fun TeakPageSourceBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier) { TeakPageRecording { content() } }
}

@Composable
fun TeakPageRecording(content: @Composable () -> Unit) = LocalThemeAdapter.current.RecordPageMaterial(content)

/** 搜索等独立浮层已录制自己的内容；位于它外侧的工具条可直接复用其显示列表。 */
@Composable
fun TeakPageMaterialFrom(source: Backdrop?, content: @Composable () -> Unit) {
    if (source == null) content()
    else LocalThemeAdapter.current.ProvideMaterialSource(rememberPageMaterialSource(source), content)
}

/** 在自定义顶栏中把凝光层与正文合成后交给前景控件采样。 */
@Composable
fun BoxScope.TeakColorTopBarGlow(
    baseColor: Color? = null, dark: Boolean? = null, content: @Composable BoxScope.() -> Unit,
) {
    TeakOverlayTopBarMaterial(baseColor, dark, content = content)
}
