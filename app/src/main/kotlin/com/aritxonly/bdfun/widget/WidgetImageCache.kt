package com.aritxonly.bdfun.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 桌面小组件本地磁盘图片缓存。
 *
 * RemoteViews 仅同步读取本地已裁剪好的 PNG（圆形头像 / 16:9 圆角封面），绝不在小组件更新线程执行网络 I/O。
 */
internal object WidgetImageCache {
    private const val DIR_NAME = "widget_images"
    private const val MAX_CACHE_FILES = 30
    private const val BILIBILI_REFERER = "https://www.bilibili.com/"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun hasCachedAvatar(context: Context, url: String): Boolean {
        val file = cacheFile(context, "avatar", url) ?: return false
        return file.exists() && file.length() > 0L
    }

    fun hasCachedCover(context: Context, url: String): Boolean {
        val file = cacheFile(context, "cover", url) ?: return false
        return file.exists() && file.length() > 0L
    }

    fun loadAvatarBitmap(context: Context, url: String): Bitmap? =
        loadCachedBitmap(cacheFile(context, "avatar", url))

    fun loadCoverBitmap(context: Context, url: String): Bitmap? =
        loadCachedBitmap(cacheFile(context, "cover", url))

    suspend fun prefetchAvatar(context: Context, url: String): Boolean =
        prefetchImage(context, "avatar", url, 192, 192) { cropCircleAvatar(it) }

    suspend fun prefetchCover(context: Context, url: String): Boolean =
        prefetchImage(context, "cover", url, 360, 240) { cropRoundedCover(it) }

    internal fun cropCircleAvatar(source: Bitmap, sizePx: Int = 96): Bitmap {
        val squareSize = minOf(source.width, source.height).coerceAtLeast(1)
        val x = ((source.width - squareSize) / 2).coerceAtLeast(0)
        val y = ((source.height - squareSize) / 2).coerceAtLeast(0)
        val square = if (source.width == squareSize && source.height == squareSize) {
            source
        } else {
            Bitmap.createBitmap(source, x, y, squareSize, squareSize)
        }
        val scaled = if (square.width == sizePx && square.height == sizePx) {
            square
        } else {
            Bitmap.createScaledBitmap(square, sizePx, sizePx, true)
        }
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val center = sizePx / 2f
        val radius = (sizePx - 2f) / 2f
        canvas.drawCircle(center, center, radius, paint)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x33FFFFFF
        }
        canvas.drawCircle(center, center, radius - 1f, strokePaint)
        if (scaled !== square && scaled !== source) scaled.recycle()
        if (square !== source) square.recycle()
        return out
    }

    internal fun cropRoundedCover(
        source: Bitmap,
        widthPx: Int = 288,
        heightPx: Int = 162,
        radiusPx: Float = 22f,
    ): Bitmap {
        val targetRatio = widthPx.toFloat() / heightPx.toFloat()
        val srcRatio = source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
        val cropW: Int
        val cropH: Int
        if (srcRatio > targetRatio) {
            cropH = source.height.coerceAtLeast(1)
            cropW = (cropH * targetRatio).toInt().coerceIn(1, source.width)
        } else {
            cropW = source.width.coerceAtLeast(1)
            cropH = (cropW / targetRatio).toInt().coerceIn(1, source.height)
        }
        val x = ((source.width - cropW) / 2).coerceAtLeast(0)
        val y = ((source.height - cropH) / 2).coerceAtLeast(0)
        val cropped = if (cropW == source.width && cropH == source.height) {
            source
        } else {
            Bitmap.createBitmap(source, x, y, cropW, cropH)
        }
        val scaled = if (cropped.width == widthPx && cropped.height == heightPx) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, widthPx, heightPx, true)
        }
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()),
            radiusPx,
            radiusPx,
            paint,
        )
        if (scaled !== cropped && scaled !== source) scaled.recycle()
        if (cropped !== source) cropped.recycle()
        return out
    }

    private suspend fun prefetchImage(
        context: Context,
        prefix: String,
        url: String,
        maxReqW: Int,
        maxReqH: Int,
        transform: (Bitmap) -> Bitmap,
    ): Boolean = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(url) ?: return@withContext false
        val target = cacheFile(context, prefix, normalized) ?: return@withContext false
        if (target.exists() && target.length() > 0L) return@withContext false
        val raw = downloadBytes(normalized) ?: return@withContext false
        val decoded = decodeSampled(raw, maxReqW, maxReqH) ?: return@withContext false
        val shaped = try {
            transform(decoded)
        } finally {
            decoded.recycle()
        }
        try {
            writePngAtomically(target, shaped)
            pruneCacheDir(target.parentFile)
            true
        } finally {
            shaped.recycle()
        }
    }

    private fun downloadBytes(url: String): ByteArray? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("Referer", BILIBILI_REFERER)
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body.bytes()
        }
    }.getOrNull()

    private fun decodeSampled(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > reqW * 2 && bounds.outHeight / sample > reqH * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun writePngAtomically(target: File, bitmap: Bitmap) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun pruneCacheDir(dir: File?) {
        val files = dir?.listFiles { f -> f.isFile && f.name.endsWith(".png") } ?: return
        if (files.size <= MAX_CACHE_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHE_FILES)
            .forEach { it.delete() }
    }

    private fun loadCachedBitmap(file: File?): Bitmap? {
        if (file == null || !file.exists() || file.length() <= 0L) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun cacheFile(context: Context, prefix: String, url: String): File? {
        val normalized = normalizeUrl(url) ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(File(context.applicationContext.cacheDir, DIR_NAME), "${prefix}_$digest.png")
    }

    private fun normalizeUrl(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> "https://${trimmed.removePrefix("http://")}"
            else -> trimmed
        }
    }
}
