package com.aritxonly.bdfun.ui

import android.graphics.Bitmap
import android.os.PowerManager
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme
import android.graphics.Color as AndroidColor

private object AmbientCoverColorCache {
    val lru = LruCache<String, Color>(16)
}

internal data class AmbientGlowGeometry(
    val centerX: Float,
    val centerY: Float,
    val horizontalRadius: Float,
    val verticalRadius: Float,
) {
    val scaleY: Float get() = verticalRadius / horizontalRadius
}

/** 保证竖向渐变在 Canvas 底边之内衰减到完全透明，避免大屏/小屏出现横向断层。 */
internal fun computeAmbientGlowGeometry(
    widthPx: Float,
    heightPx: Float,
    centerYPx: Float,
): AmbientGlowGeometry {
    val clampedCenterY = centerYPx.coerceIn(0f, heightPx)
    val horizontalRadius = (widthPx * 0.88f).coerceAtLeast(1f)
    val availableBelow = (heightPx - clampedCenterY).coerceAtLeast(1f)
    val verticalRadius = (availableBelow * 0.96f).coerceAtLeast(1f)
    return AmbientGlowGeometry(
        centerX = widthPx * 0.5f,
        centerY = clampedCenterY,
        horizontalRadius = horizontalRadius,
        verticalRadius = verticalRadius,
    )
}

/**
 * 竖屏 Ambient Mode（路线 1 · 超低功耗）：
 * 从已缓存的视频封面抽样主色，在播放器底部向下铺开柔和低频光晕；仅深色主题且非省电模式下生效。
 */
@Composable
internal fun BoxScope.VideoAmbientGlow(
    coverUrl: String,
    playerBlockHeight: Dp,
    visible: Boolean,
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.2f
    if (!visible || !isDark || coverUrl.isBlank()) return
    val context = LocalContext.current
    val powerSave = remember(context) {
        runCatching { context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true }.getOrDefault(false)
    }
    if (powerSave) return

    var sampledColor by remember(coverUrl) { mutableStateOf(AmbientCoverColorCache.lru.get(coverUrl)) }
    LaunchedEffect(coverUrl) {
        if (sampledColor != null) return@LaunchedEffect
        val color = withContext(Dispatchers.Default) {
            val request = ImageRequest.Builder(context)
                .data(coverUrl)
                .size(32, 18)
                .allowHardware(false)
                .build()
            val result = runCatching {
                SingletonImageLoader.get(context).execute(request) as? SuccessResult
            }.getOrNull()
            val bitmap = (result?.image as? BitmapImage)?.bitmap ?: return@withContext null
            extractAmbientGlowColor(bitmap)
        }
        if (color != null) {
            AmbientCoverColorCache.lru.put(coverUrl, color)
            sampledColor = color
        }
    }

    val animatedColor by animateColorAsState(
        targetValue = sampledColor ?: Color.Transparent,
        animationSpec = tween(durationMillis = 650),
        label = "ambientGlowColor",
    )
    if (animatedColor.alpha <= 0.01f) return

    Canvas(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(playerBlockHeight + 300.dp),
    ) {
        val glow = computeAmbientGlowGeometry(
            widthPx = size.width,
            heightPx = size.height,
            centerYPx = playerBlockHeight.toPx(),
        )
        val brush = Brush.radialGradient(
            0f to animatedColor.copy(alpha = 0.26f),
            0.28f to animatedColor.copy(alpha = 0.17f),
            0.55f to animatedColor.copy(alpha = 0.08f),
            0.80f to animatedColor.copy(alpha = 0.02f),
            1f to Color.Transparent,
            center = Offset(glow.centerX, glow.centerY),
            radius = glow.horizontalRadius,
        )
        withTransform({
            scale(scaleX = 1f, scaleY = glow.scaleY, pivot = Offset(glow.centerX, glow.centerY))
        }) {
            drawCircle(
                brush = brush,
                radius = glow.horizontalRadius,
                center = Offset(glow.centerX, glow.centerY),
            )
        }
    }
}

internal fun extractAmbientGlowColor(bitmap: Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val hsv = FloatArray(3)
    var weightSum = 0f
    var rSum = 0f
    var gSum = 0f
    var bSum = 0f
    for (pixel in pixels) {
        val a = AndroidColor.alpha(pixel)
        if (a < 128) continue
        AndroidColor.colorToHSV(pixel, hsv)
        if (hsv[2] < 0.14f) continue
        if (hsv[1] < 0.08f && hsv[2] > 0.88f) continue
        val weight = 0.35f + hsv[1] * 1.65f
        rSum += AndroidColor.red(pixel) * weight
        gSum += AndroidColor.green(pixel) * weight
        bSum += AndroidColor.blue(pixel) * weight
        weightSum += weight
    }
    if (weightSum <= 0.01f) return null
    val avgRgb = AndroidColor.rgb(
        (rSum / weightSum).toInt().coerceIn(0, 255),
        (gSum / weightSum).toInt().coerceIn(0, 255),
        (bSum / weightSum).toInt().coerceIn(0, 255),
    )
    AndroidColor.colorToHSV(avgRgb, hsv)
    hsv[1] = hsv[1].coerceIn(0.35f, 0.78f)
    hsv[2] = hsv[2].coerceIn(0.42f, 0.68f)
    return Color(AndroidColor.HSVToColor(hsv))
}
