package com.aritxonly.bdfun.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import com.aritxonly.bdfun.infra.bili.VideoShot
import com.aritxonly.bdfun.infra.bili.loadVideoShot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val chapterSpriteCache = android.util.LruCache<String, Bitmap>(8)

private data class SeekFrameSnapshot(
    val bitmap: Bitmap,
    val offset: IntOffset,
    val size: IntSize,
)

private class VideoShotFrameResolver(
    val data: VideoShot,
    val centerIndex: Int,
    private val sheetCache: Map<String, Bitmap>,
    private val lastFrame: SeekFrameSnapshot?,
) {
    fun resolve(frameIndex: Int, fallbackToLast: Boolean): SeekFrameSnapshot? {
        if (frameIndex !in data.times.indices) return null
        val perImage = (data.columns * data.rows).coerceAtLeast(1)
        val url = data.images.getOrNull(frameIndex / perImage) ?: return null
        val local = frameIndex % perImage
        val x = (local % data.columns) * data.width
        val y = (local / data.columns) * data.height
        val bmp = sheetCache[url]?.takeIf {
            x >= 0 && y >= 0 && x + data.width <= it.width && y + data.height <= it.height
        }
        return if (bmp != null) {
            SeekFrameSnapshot(bmp, IntOffset(x, y), IntSize(data.width, data.height))
        } else if (fallbackToLast) {
            lastFrame
        } else {
            null
        }
    }
}

@Composable
private fun rememberVideoShotResolver(
    bvid: String,
    cid: Long,
    positionMs: Long,
): Pair<VideoShotFrameResolver?, SeekFrameSnapshot?> {
    val shot by produceState<VideoShot?>(null, bvid, cid) {
        value = null
        if (bvid.isNotBlank() && cid > 0) value = loadVideoShot(bvid, cid)
    }
    val data = shot ?: return null to null
    val rawIndex = data.times.binarySearch((positionMs / 1000L).toInt())
    val frame = (if (rawIndex >= 0) rawIndex else (-rawIndex - 2)).coerceIn(0, data.times.lastIndex.coerceAtLeast(0))
    val perImage = (data.columns * data.rows).coerceAtLeast(1)
    val pageIndex = frame / perImage
    val url = data.images.getOrNull(pageIndex) ?: return null to null
    val context = LocalContext.current
    val sheetCache = remember(bvid, cid) { mutableStateMapOf<String, Bitmap>() }
    var lastFrame by remember(bvid, cid) { mutableStateOf<SeekFrameSnapshot?>(null) }

    LaunchedEffect(url, bvid, cid) {
        if (url in sheetCache) return@LaunchedEffect
        val loaded = loadSpriteSheetBitmap(context, url) ?: return@LaunchedEffect
        if (sheetCache.size >= 6) {
            sheetCache.keys.firstOrNull { it != url }?.let(sheetCache::remove)
        }
        sheetCache[url] = loaded
    }

    LaunchedEffect(data, pageIndex) {
        listOfNotNull(
            data.images.getOrNull(pageIndex - 1),
            data.images.getOrNull(pageIndex + 1),
        ).forEach { neighbor ->
            if (neighbor !in sheetCache) {
                loadSpriteSheetBitmap(context, neighbor)?.let { bmp ->
                    if (sheetCache.size < 6) sheetCache[neighbor] = bmp
                }
            }
        }
    }

    val resolver = VideoShotFrameResolver(data, frame, sheetCache, lastFrame)
    val current = resolver.resolve(frame, fallbackToLast = false)
    if (current != null && current !== lastFrame) {
        lastFrame = current
    }
    return resolver to (current ?: lastFrame)
}

@Composable
internal fun PlayerSeekThumbnail(
    bvid: String,
    cid: Long,
    positionMs: Long,
    modifier: Modifier,
    borderColor: Color = Color.White,
): Boolean {
    val (_, snapshot) = rememberVideoShotResolver(bvid, cid, positionMs)
    val frame = snapshot ?: return false
    SpriteFrameBox(
        snapshot = frame,
        modifier = modifier,
        shape = ContinuousCornerShape(12.dp),
        borderWidth = 1.5.dp,
        borderColor = borderColor,
    )
    return true
}

@Composable
internal fun PlayerSeekFilmstrip(
    bvid: String,
    cid: Long,
    positionMs: Long,
    modifier: Modifier,
    cancelArmed: Boolean = false,
): Boolean {
    val (resolver, center) = rememberVideoShotResolver(bvid, cid, positionMs)
    if (resolver == null || center == null) return false
    val prev = resolver.resolve(resolver.centerIndex - 1, fallbackToLast = false)
    val next = resolver.resolve(resolver.centerIndex + 1, fallbackToLast = false)
    val sideShape = ContinuousCornerShape(9.dp)
    val centerShape = ContinuousCornerShape(12.dp)
    val sideBorder = Color.White.copy(alpha = 0.28f)
    val centerBorder = if (cancelArmed) Color(0xFFFF5A5F) else Color.White

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (prev != null) {
            SpriteFrameBox(
                snapshot = prev,
                modifier = Modifier.weight(0.56f).fillMaxHeight(0.76f).alpha(0.56f),
                shape = sideShape,
                borderWidth = 1.dp,
                borderColor = sideBorder,
            )
        } else {
            Spacer(Modifier.weight(0.56f))
        }
        SpriteFrameBox(
            snapshot = center,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            shape = centerShape,
            borderWidth = 1.75.dp,
            borderColor = centerBorder,
        )
        if (next != null) {
            SpriteFrameBox(
                snapshot = next,
                modifier = Modifier.weight(0.56f).fillMaxHeight(0.76f).alpha(0.56f),
                shape = sideShape,
                borderWidth = 1.dp,
                borderColor = sideBorder,
            )
        } else {
            Spacer(Modifier.weight(0.56f))
        }
    }
    return true
}

@Composable
internal fun PlayerChapterThumbnailFrame(
    bvid: String,
    cid: Long,
    positionMs: Long,
    modifier: Modifier,
): Boolean {
    if (bvid.isBlank() || cid <= 0L) return false
    val shot by produceState<VideoShot?>(null, bvid, cid) {
        value = null
        value = loadVideoShot(bvid, cid)
    }
    val data = shot ?: return false
    val rawIndex = data.times.binarySearch((positionMs / 1000L).toInt())
    val frame = (if (rawIndex >= 0) rawIndex else (-rawIndex - 2))
        .coerceIn(0, data.times.lastIndex.coerceAtLeast(0))
    val perImage = (data.columns * data.rows).coerceAtLeast(1)
    val url = data.images.getOrNull(frame / perImage) ?: return false
    val local = frame % perImage
    val x = (local % data.columns) * data.width
    val y = (local / data.columns) * data.height
    val context = LocalContext.current
    var sheetBitmap by remember(url) { mutableStateOf(chapterSpriteCache.get(url)) }
    LaunchedEffect(url) {
        if (sheetBitmap == null) {
            val loaded = loadSpriteSheetBitmap(context, url) ?: return@LaunchedEffect
            chapterSpriteCache.put(url, loaded)
            sheetBitmap = loaded
        }
    }
    val bmp = sheetBitmap ?: return false
    if (x < 0 || y < 0 || x + data.width > bmp.width || y + data.height > bmp.height) return false
    val offset = IntOffset(x, y)
    val frameSize = IntSize(data.width, data.height)
    Canvas(modifier) {
        drawImage(
            bmp.asImageBitmap(),
            srcOffset = offset,
            srcSize = frameSize,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        )
    }
    return true
}

@Composable
private fun SpriteFrameBox(
    snapshot: SeekFrameSnapshot,
    modifier: Modifier,
    shape: Shape,
    borderWidth: Dp,
    borderColor: Color,
) {
    Canvas(modifier.clip(shape).border(borderWidth, borderColor, shape)) {
        drawImage(
            snapshot.bitmap.asImageBitmap(),
            srcOffset = snapshot.offset,
            srcSize = snapshot.size,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        )
    }
}

private suspend fun loadSpriteSheetBitmap(
    context: android.content.Context,
    url: String,
): Bitmap? = withContext(Dispatchers.IO) {
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(Size.ORIGINAL)
        .allowHardware(false)
        .httpHeaders(NetworkHeaders.Builder().set("Referer", "https://www.bilibili.com/").build())
        .build()
    val result = runCatching { SingletonImageLoader.get(context).execute(request) as? SuccessResult }.getOrNull()
    (result?.image as? BitmapImage)?.bitmap
}
