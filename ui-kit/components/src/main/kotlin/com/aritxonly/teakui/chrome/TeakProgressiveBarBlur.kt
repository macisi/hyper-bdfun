package com.aritxonly.teakui.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import com.aritxonly.teakui.material.reader
import com.aritxonly.teakui.material.rememberGlassSample
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur

private const val ProgressiveTopBarEdgeFadeStart = 0.88f

@Composable
fun Modifier.sharedProgressiveTopBarBackdrop(backdrop: Backdrop): Modifier {
    val sample = rememberGlassSample(backdrop, TeakChromeDefaults.BarBlurRadius)
    return then(sample?.position ?: Modifier).progressiveTopBarBackdrop(sample?.reader() ?: backdrop)
}

fun Modifier.progressiveTopBarBackdrop(backdrop: Backdrop): Modifier = progressiveTextureBlur(
    backdrop = backdrop,
    shape = RectangleShape,
    blurRadius = TeakChromeDefaults.BarBlurRadius,
    gradient = TeakBarProgressiveBlur,
)

/** 模糊半径归零时采样层依然在绘制。让末端的采样像素逐渐交还给底下的正文。 */
fun Modifier.progressiveTopBarEdgeLayer(progress: State<Float>): Modifier =
    graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        compositingStrategy = CompositingStrategy.Offscreen
    }.drawWithCache {
        val tail = Brush.verticalGradient(
            ProgressiveTopBarEdgeFadeStart to Color.White,
            1f to Color.Transparent,
        )
        onDrawWithContent {
            drawContent()
            drawRect(brush = tail, blendMode = BlendMode.DstIn)
        }
    }
