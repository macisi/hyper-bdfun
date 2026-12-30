package com.aritxonly.teakui.hyper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.LocalTopBarScrollProgress
import com.aritxonly.teakui.chrome.LocalTopBarButtonMaterialProgress
import com.aritxonly.teakui.material.*
import com.aritxonly.teakui.navigation.ScrollableSegment
import com.aritxonly.teakui.navigation.AdaptiveScrollableTabs
import com.aritxonly.teakui.navigation.ImmersiveTextTabRow
import com.aritxonly.teakui.adapter.TeakPageMaterialSource
import com.aritxonly.teakui.chrome.rememberMiuixMaterialSource
import com.aritxonly.teakui.adapter.MaterialRenderer
import com.aritxonly.teakui.adapter.ThemeImplementation
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
private fun materialProgress(): Float {
    val scroll = LocalTopBarScrollProgress.current ?: return 1f
    return maxOf(scroll, LocalTopBarButtonMaterialProgress.current.value).coerceIn(0f, 1f)
}

@ThemeImplementation
internal object HyperMaterial : MaterialRenderer {
    @Composable override fun glassSurface(shape: Shape, source: TeakPageMaterialSource?,
        tint: androidx.compose.ui.graphics.Color?, neutral: Boolean, panel: Boolean,
        recipe: @Composable () -> Modifier): Modifier = recipe()

    @Composable override fun ProvideMaterialSource(source: TeakPageMaterialSource?, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalSystemGlassBackdrop provides rememberMiuixMaterialSource(source), content = content)
    }

    @Composable override fun systemMaterialShadow(shape: Shape, alpha: Float, alphaProvider: (() -> Float)?): Modifier =
        Modifier.hyperMaterialControlShadow(shape, alpha, alphaProvider)

    @Composable override fun systemMaterialSurface(): Modifier =
        systemMaterialSurface(TeakGlassDefaults.Shape, interactive = false)

    @Composable override fun systemMaterialSurface(shape: Shape, interactive: Boolean): Modifier {
        val colors = MiuixTheme.colorScheme
        val flat = colors.surfaceContainer
        val backdrop = LocalSystemGlassBackdrop.current
        val progress = materialProgress()
        val base = Modifier.clip(shape)
        if (backdrop == null || progress <= 0f) return base.background(flat)
        val spec = LocalTeakMaterialSpec.current
        val dark = colors.onBackground.luminance() > .5f
        val tint = spec.fineTuning.softGlassTintColor(dark).copy(alpha = spec.navigationTintAlpha)
        val shadow = if (spec.textureBlurEnabled) systemMaterialShadow(shape, progress) else Modifier
        return shadow.then(base).teakGlassMaterial(spec, backdrop, shape, tint, isDark = dark,
            recipe = TeakGlassRecipes.floatingNavigation(spec.fineTuning))
            .background(flat.copy(alpha = 1f - progress))
    }
}

@Composable
internal fun HyperSegment(labels: List<String>, selected: Int, select: (Int) -> Unit,
    modifier: Modifier, material: Boolean, position: State<Float>?, overflowSlots: Int?, fullWidth: Boolean = false) {
    val backdrop = if (material) LocalSystemGlassBackdrop.current else null
    val progress = if (backdrop == null) 0f else materialProgress()
    if (fullWidth || (overflowSlots == null && position == null)) {
        ImmersiveTextTabRow(labels, selected, select, modifier, materialProgress = progress, backdrop = backdrop,
            fullWidth = fullWidth, position = position)
    } else {
        CompositionLocalProvider(LocalTeakBackdrop provides backdrop) {
            BoxWithConstraints(modifier) {
                val slots = overflowSlots ?: labels.size
                val itemWidth = minOf(64.dp, ((maxWidth - 8.dp) / slots).coerceAtLeast(1.dp))
                if (overflowSlots == null) {
                    AdaptiveScrollableTabs(labels, selected, select, itemWidth = itemWidth,
                        materialAlpha = progress, position = position)
                } else {
                    ScrollableSegment(labels, selected, select, Modifier, itemWidth, progress, position, slots)
                }
            }
        }
    }
}
