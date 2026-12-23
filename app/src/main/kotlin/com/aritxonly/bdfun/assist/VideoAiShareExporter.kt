package com.aritxonly.bdfun.assist

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.core.content.FileProvider
import com.aritxonly.bdfun.core.domain.VideoAiContextBundle
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val AI_CONTEXT_CACHE_DIR = "ai-context"
private const val MAX_CACHED_AI_FILES = 10
private const val MAX_CAPTURE_WIDTH_PX = 1280
private const val FRAME_JPEG_QUALITY = 85

fun writeAiMarkdownFile(context: Context, bundle: VideoAiContextBundle): Uri? = runCatching {
    val dir = File(context.cacheDir, AI_CONTEXT_CACHE_DIR).apply { mkdirs() }
    val safeName = bundle.fileName
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .ifBlank { "video_ai_context.md" }
    val outFile = File(dir, safeName)
    outFile.writeText(bundle.markdown, Charsets.UTF_8)
    pruneAiCacheDirectory(dir, MAX_CACHED_AI_FILES)
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
}.getOrNull()

suspend fun captureCurrentWindowFrame(
    context: Context,
    window: Window?,
    bvid: String,
    playerBottomPx: Float,
): Uri? {
    if (window == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    return try {
        val decor = window.decorView
        val width = decor.width
        val fullHeight = decor.height
        if (width <= 0 || fullHeight <= 0) return null
        val minCropHeight = minOf(200, fullHeight)
        val captureHeight = if (playerBottomPx > 0f) {
            playerBottomPx.toInt().coerceIn(minCropHeight, fullHeight)
        } else {
            fullHeight
        }
        val srcRect = Rect(0, 0, width, captureHeight)
        val scale = if (width > MAX_CAPTURE_WIDTH_PX) MAX_CAPTURE_WIDTH_PX.toFloat() / width.toFloat() else 1f
        val dstWidth = (width * scale).toInt().coerceAtLeast(1)
        val dstHeight = (captureHeight * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(dstWidth, dstHeight, Bitmap.Config.ARGB_8888)
        val copyCode = requestWindowPixelCopy(window, srcRect, bitmap)
        if (copyCode != PixelCopy.SUCCESS) {
            bitmap.recycle()
            return null
        }
        val safeStem = bvid.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "video" }
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, AI_CONTEXT_CACHE_DIR).apply { mkdirs() }
                val outFile = File(dir, "${safeStem}_frame.jpg")
                FileOutputStream(outFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, FRAME_JPEG_QUALITY, out)) {
                        return@withContext null
                    }
                    out.flush()
                }
                pruneAiCacheDirectory(dir, MAX_CACHED_AI_FILES)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            } finally {
                bitmap.recycle()
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }
}

fun copyAiContextToClipboard(context: Context, text: String): Boolean {
    if (text.isBlank()) return false
    return runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("bdFun Neo AI 视频上下文", text))
        true
    }.getOrDefault(false)
}

fun shareAiContextFiles(
    context: Context,
    bundle: VideoAiContextBundle,
    mdUri: Uri?,
    frameUri: Uri?,
) {
    val subject = bundle.fileName.removeSuffix(".md").ifBlank { "AI 视频上下文" }
    val sendIntent = when {
        mdUri != null && frameUri != null -> Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(mdUri, frameUri))
            putExtra(Intent.EXTRA_TEXT, bundle.plainText)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            clipData = ClipData.newUri(context.contentResolver, bundle.fileName, mdUri).apply {
                addItem(ClipData.Item(frameUri))
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        mdUri != null -> Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_STREAM, mdUri)
            putExtra(Intent.EXTRA_TEXT, bundle.plainText)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            clipData = ClipData.newUri(context.contentResolver, bundle.fileName, mdUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        frameUri != null -> Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, frameUri)
            putExtra(Intent.EXTRA_TEXT, bundle.plainText)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            clipData = ClipData.newUri(context.contentResolver, subject, frameUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        else -> Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, bundle.plainText)
            putExtra(Intent.EXTRA_SUBJECT, subject)
        }
    }
    val chooser = Intent.createChooser(sendIntent, "发送给 AI 助手").apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
}

fun buildAiDragClipData(
    context: Context,
    bundle: VideoAiContextBundle,
    mdUri: Uri?,
): ClipData {
    val label = bundle.fileName.ifBlank { "bdFun Neo AI 视频上下文" }
    if (mdUri == null) {
        return ClipData.newPlainText(label, bundle.plainText)
    }
    val resolvedMime = runCatching { context.contentResolver.getType(mdUri) }.getOrNull()
    val mimeTypes = listOfNotNull(
        ClipDescription.MIMETYPE_TEXT_PLAIN,
        "text/markdown",
        resolvedMime?.takeIf { it != ClipDescription.MIMETYPE_TEXT_PLAIN && it != "text/markdown" },
    ).toTypedArray()
    val description = ClipDescription(label, mimeTypes)
    return ClipData(description, ClipData.Item(bundle.plainText, null, mdUri))
}

private suspend fun requestWindowPixelCopy(window: Window, srcRect: Rect, dest: Bitmap): Int =
    suspendCancellableCoroutine { cont ->
        runCatching {
            PixelCopy.request(
                window,
                srcRect,
                dest,
                { code -> if (cont.isActive) cont.resume(code) },
                Handler(Looper.getMainLooper()),
            )
        }.onFailure { err ->
            if (cont.isActive) cont.resumeWithException(err)
        }
    }

private fun pruneAiCacheDirectory(dir: File, keepCount: Int) {
    val files = dir.listFiles()?.filter { it.isFile } ?: return
    if (files.size <= keepCount) return
    files.sortedByDescending { it.lastModified() }
        .drop(keepCount)
        .forEach { runCatching { it.delete() } }
}
