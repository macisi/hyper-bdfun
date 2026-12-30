package com.aritxonly.teakui.adapter

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density

/** 页面已录制的绘制结果。坐标、缩放及亚像素补偿在实际绘制时读取。 */
interface TeakPageMaterialSource {
    val isCoordinatesDependent: Boolean
    val backdropCoordinates: LayoutCoordinates? get() = null
    val offsetResidualX: Float get() = 0f
    val offsetResidualY: Float get() = 0f
    fun draw(scope: DrawScope, density: Density, coordinates: LayoutCoordinates?,
        transform: (GraphicsLayerScope.() -> Unit)?, downscaleFactor: Float)
}

@ThemeImplementation
interface PageMaterialRenderer {
    /** 页面可以复用传入的录层，也可在此建立主题自己的采样源。 */
    @Composable fun ProvidePageMaterial(source: TeakPageMaterialSource?, blurEnabled: Boolean, content: @Composable () -> Unit) =
        ProvideMaterialSource(source, content)
    @Composable fun capturePageMaterial(modifier: Modifier): Modifier = modifier
    /** 正文录制时切断对自己的采样，避免循环读取正在绘制的图层。 */
    @Composable fun RecordPageMaterial(content: @Composable () -> Unit) = ProvideMaterialSource(null, content)
    /** 为独立搜索浮层等临时切换材质源。 */
    @Composable fun ProvideMaterialSource(source: TeakPageMaterialSource?, content: @Composable () -> Unit) = content()
}
