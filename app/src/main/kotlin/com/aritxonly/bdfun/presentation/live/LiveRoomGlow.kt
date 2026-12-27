package com.aritxonly.bdfun.ui

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.aritxonly.teakui.chrome.TeakMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val neutralSeed = Color(0xFF73798C)
internal val LocalRoomSeed = compositionLocalOf { neutralSeed }

@Composable
internal fun rememberRoomSeed(cover: String): Color {
    val context = LocalContext.current
    var seed by remember(cover) { mutableStateOf(neutralSeed) }
    LaunchedEffect(cover) {
        if (cover.isBlank()) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(cover).size(72)
            .allowHardware(false).crossfade(false).build()
        val result = runCatching { SingletonImageLoader.get(context).execute(request) }.getOrNull()
        val image = (result as? SuccessResult)?.image ?: return@LaunchedEffect
        val bitmap = runCatching { image.toBitmap() }.getOrNull() ?: return@LaunchedEffect
        seed = withContext(Dispatchers.Default) {
            if (bitmap.isRecycled) return@withContext neutralSeed
            val sample = android.graphics.Bitmap.createScaledBitmap(bitmap, 48, 48, true)
            val pixels = IntArray(48 * 48)
            sample.getPixels(pixels, 0, 48, 0, 0, 48, 48)
            val rgb = roomSeed(pixels) ?: return@withContext neutralSeed
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(rgb, hsv)
            Color.hsv(hsv[0], hsv[1].coerceIn(0.28f, 0.72f), 0.85f)
        }
    }
    return animateColorAsState(seed, tween(if (TeakMotion.enabled) 420 else 0), label = "roomSeed").value
}

// 每通道取高四位聚类，降低黑边、文字和灰色区域对主色的干扰。
internal fun roomSeed(pixels: IntArray): Int? {
    val weights = LongArray(4096)
    var best = -1
    for (pixel in pixels) {
        if (pixel ushr 24 < 128) continue
        val r = pixel ushr 16 and 255
        val g = pixel ushr 8 and 255
        val b = pixel and 255
        val chroma = maxOf(r, g, b) - minOf(r, g, b)
        if (chroma < 12 || maxOf(r, g, b) < 36 || minOf(r, g, b) > 228) continue
        val bin = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
        weights[bin] += chroma.toLong() + 24
        if (best < 0 || weights[bin] > weights[best]) best = bin
    }
    if (best < 0) return null
    return 0xFF080808.toInt() or ((best and 0xF00) shl 12) or
        ((best and 0xF0) shl 8) or ((best and 0xF) shl 4)
}

@Composable
internal fun Modifier.roomGlow(): Modifier {
    val seed = LocalRoomSeed.current
    return drawWithCache {
        val radius = size.maxDimension.coerceAtLeast(1f)
        fun bloom(x: Float, y: Float, spread: Float, intensity: Float) = Brush.radialGradient(
            0f to seed.copy(alpha = intensity),
            0.46f to seed.copy(alpha = intensity * 0.54f),
            1f to seed.copy(alpha = 0f),
            center = Offset(size.width * x, size.height * y), radius = radius * spread,
        )
        val upper = bloom(0.04f, 0.24f, 0.60f, 0.36f)
        val lower = bloom(1.04f, 0.56f, 0.48f, 0.24f)
        val edge = bloom(0.08f, 0.93f, 0.32f, 0.12f)
        onDrawBehind {
            drawRect(Color.Black)
            drawRect(upper)
            drawRect(lower)
            drawRect(edge)
        }
    }
}
