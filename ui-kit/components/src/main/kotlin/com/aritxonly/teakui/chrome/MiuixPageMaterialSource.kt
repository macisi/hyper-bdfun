package com.aritxonly.teakui.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import com.aritxonly.teakui.adapter.TeakPageMaterialSource
import com.aritxonly.teakui.adapter.ThemeImplementation
import top.yukonga.miuix.kmp.blur.Backdrop

private class MiuixPageMaterialSource(val original: Backdrop) : TeakPageMaterialSource {
    override val isCoordinatesDependent get() = original.isCoordinatesDependent
    override val backdropCoordinates get() = original.backdropCoordinates
    override val offsetResidualX get() = original.offsetResidualX
    override val offsetResidualY get() = original.offsetResidualY
    override fun draw(scope: DrawScope, density: Density, coordinates: LayoutCoordinates?,
        transform: (GraphicsLayerScope.() -> Unit)?, downscaleFactor: Float) {
        with(original) { scope.drawBackdrop(density, coordinates, transform, downscaleFactor) }
    }
}

@Composable
internal fun rememberPageMaterialSource(backdrop: Backdrop?): TeakPageMaterialSource? =
    remember(backdrop) { backdrop?.let(::MiuixPageMaterialSource) }

/** 已从 MIUIX 录制的页面直接交回原图层，保留原生区域裁剪和采样行为。 */
@ThemeImplementation
@Composable
fun rememberMiuixMaterialSource(source: TeakPageMaterialSource?): Backdrop? = remember(source) {
    when (source) {
        null -> null
        is MiuixPageMaterialSource -> source.original
        else -> object : Backdrop {
            override val isCoordinatesDependent get() = source.isCoordinatesDependent
            override val backdropCoordinates get() = source.backdropCoordinates
            override val offsetResidualX get() = source.offsetResidualX
            override val offsetResidualY get() = source.offsetResidualY
            override fun DrawScope.drawBackdrop(density: Density, coordinates: LayoutCoordinates?,
                layerBlock: (GraphicsLayerScope.() -> Unit)?, downscaleFactor: Float) {
                source.draw(this, density, coordinates, layerBlock, downscaleFactor)
            }
        }
    }
}
