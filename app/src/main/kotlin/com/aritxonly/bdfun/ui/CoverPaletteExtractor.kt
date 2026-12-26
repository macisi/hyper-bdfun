package com.aritxonly.bdfun.ui

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import com.aritxonly.bdfun.core.domain.AudioAmbientPalette
import com.aritxonly.bdfun.core.domain.DefaultAudioAmbientPalette
import com.aritxonly.bdfun.core.domain.extractAudioAmbientPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val coverPaletteCache = LruCache<String, AudioAmbientPalette>(64)

private class CoverPaletteStateHolder(initial: AudioAmbientPalette) {
    var palette by mutableStateOf(initial)
}

/** 异步从 32x32 封面缩略图提取低眩光氛围三色并缓存在 LRU 内存中。 */
@Composable
internal fun rememberCoverAmbientPalette(coverUrl: String): AudioAmbientPalette {
    val context = LocalContext.current
    val initial = remember(coverUrl) {
        if (coverUrl.isBlank()) DefaultAudioAmbientPalette
        else coverPaletteCache.get(coverUrl) ?: DefaultAudioAmbientPalette
    }
    val state = remember(coverUrl) { CoverPaletteStateHolder(initial) }
    LaunchedEffect(coverUrl) {
        if (coverUrl.isBlank()) {
            state.palette = DefaultAudioAmbientPalette
            return@LaunchedEffect
        }
        coverPaletteCache.get(coverUrl)?.let { cached ->
            state.palette = cached
            return@LaunchedEffect
        }
        val request = ImageRequest.Builder(context)
            .data(coverUrl)
            .size(32)
            .allowHardware(false)
            .crossfade(false)
            .build()
        val result = runCatching {
            SingletonImageLoader.get(context).execute(request)
        }.getOrNull() as? SuccessResult ?: return@LaunchedEffect
        val drawable = result.image.asDrawable(context.resources)
        val extracted = withContext(Dispatchers.Default) {
            sampleCoverPalette(drawable)
        } ?: return@LaunchedEffect
        coverPaletteCache.put(coverUrl, extracted)
        state.palette = extracted
    }
    return state.palette
}

private fun sampleCoverPalette(drawable: android.graphics.drawable.Drawable?): AudioAmbientPalette? {
    val source = (drawable as? BitmapDrawable)?.bitmap ?: return null
    if (source.isRecycled) return null
    return runCatching {
        val readable = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        } else {
            source
        }
        val scaled = if (readable.width > 32 || readable.height > 32) {
            Bitmap.createScaledBitmap(readable, 32, 32, true)
        } else {
            readable
        }
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        if (scaled !== readable && scaled !== source) scaled.recycle()
        if (readable !== source) readable.recycle()
        extractAudioAmbientPalette(pixels)
    }.getOrNull()
}
