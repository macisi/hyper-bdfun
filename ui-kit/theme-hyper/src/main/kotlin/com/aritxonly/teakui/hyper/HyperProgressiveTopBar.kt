package com.aritxonly.teakui.hyper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import com.aritxonly.teakui.adapter.ProgressiveTopBarLayers
import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.sharedProgressiveTopBarBackdrop
import com.aritxonly.teakui.chrome.progressiveTopBarEdgeLayer
import com.aritxonly.teakui.material.GlassSurfaceRole
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.material.officialMiuixGlassMaterial

@OptIn(ThemeImplementation::class)
internal object HyperProgressiveTopBar : ProgressiveTopBarLayers {

    @Composable
    override fun Background(
        progress: State<Float>,
        modifier: Modifier,
    ) {
        val visible = androidx.compose.runtime.remember(progress) {
            androidx.compose.runtime.derivedStateOf { progress.value > 0.001f }
        }
        if (!visible.value) return
        val surface = MaterialTheme.colorScheme.surface
        val advancedMaterial = LocalTeakMaterialSpec.current
        val backdrop = LocalTeakBackdrop.current
        if (advancedMaterial.useOfficialMiuixGlass && advancedMaterial.textureBlurEnabled &&
            backdrop != null && top.yukonga.miuix.kmp.material.isRuntimeShaderSupported()) {
            // Keep the app's edge fade and scroll ownership, with the official action-bar body.
            Box(modifier.graphicsLayer {
                alpha = progress.value.coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.Offscreen
            }.drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White,
                        TeakChromeDefaults.BarBlurStartFraction to Color.White,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }.officialMiuixGlassMaterial(
                backdrop = backdrop,
                shape = RectangleShape,
                isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f,
                role = GlassSurfaceRole.TopBar,
            ))
            return
        }
        val usesBackdrop = advancedMaterial.enabled && backdrop != null
        val materialLayer = if (usesBackdrop) Modifier.progressiveTopBarEdgeLayer(progress)
            else Modifier.graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
        Box(modifier.then(materialLayer)) {
            if (usesBackdrop) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .sharedProgressiveTopBarBackdrop(requireNotNull(backdrop)),
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to surface.copy(alpha = TeakChromeDefaults.BarTintAlpha),
                                0.80f to Color.Transparent,
                                1f to Color.Transparent,
                            ),
                        ),
                    ),
            )
        }
    }
}
