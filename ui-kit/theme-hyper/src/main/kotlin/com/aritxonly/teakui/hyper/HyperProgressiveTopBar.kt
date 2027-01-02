package com.aritxonly.teakui.hyper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import com.aritxonly.teakui.adapter.ProgressiveTopBarLayers
import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.sharedProgressiveTopBarBackdrop
import com.aritxonly.teakui.chrome.progressiveTopBarEdgeLayer
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

@OptIn(ThemeImplementation::class)
internal object HyperProgressiveTopBar : ProgressiveTopBarLayers {

    @Composable
    override fun Background(
        progress: State<Float>,
        modifier: Modifier,
    ) {
        val visible = remember(progress) {
            derivedStateOf { progress.value > 0.001f }
        }
        if (!visible.value) return
        val surface = MaterialTheme.colorScheme.surface
        val advancedMaterial = LocalTeakMaterialSpec.current
        val backdrop = LocalTeakBackdrop.current
        if (advancedMaterial.useOfficialMiuixGlass && advancedMaterial.textureBlurEnabled &&
            backdrop != null && isRuntimeShaderSupported()) {
            val scrimBrush = remember(surface) {
                Brush.verticalGradient(
                    0f to surface.copy(alpha = 0.56f),
                    0.25f to surface.copy(alpha = 0.48f),
                    0.5f to surface.copy(alpha = 0.34f),
                    0.75f to surface.copy(alpha = 0.16f),
                    0.9f to surface.copy(alpha = 0.05f),
                    1f to Color.Transparent,
                )
            }
            Box(
                modifier
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = GlassTopAppBarDefaults.ProgressiveBlurRadius.value,
                        gradient = ProgressiveBlur.Top,
                        enabled = visible.value,
                    )
                    .drawWithContent {
                        drawContent()
                        drawRect(brush = scrimBrush)
                    },
            )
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
