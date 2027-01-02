package com.aritxonly.bdfun

import android.app.Activity
import android.app.ActivityManager
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup

// 收起末段的底图会直接交接给列表。优先按屏幕像素采样，避免小字被二次插值。
internal fun oneTakeCaptureScale(width: Int, height: Int, lowRam: Boolean): Double {
    val budget = if (lowRam) 1_500_000.0 else 4_500_000.0
    return kotlin.math.sqrt(budget / (width.toDouble() * height)).coerceAtMost(1.0)
}

/** Window PixelCopy 不包含独立的 SurfaceView。把视频帧填进透明孔，保留其上的弹幕和控件。 */
internal fun captureOneTakeWindow(activity: Activity, done: (Bitmap?) -> Unit) {
    val decor = activity.window.decorView
    val width = decor.width
    val height = decor.height
    if (width <= 0 || height <= 0) return done(null)
    val bitmap = allocateCaptureBitmap(activity, width, height) ?: return done(null)
    val handler = Handler(Looper.getMainLooper())
    val video = decor.videoSurface()
    val bounds = video?.let {
        val location = IntArray(2)
        it.getLocationInWindow(location)
        Rect(location[0], location[1], location[0] + it.width, location[1] + it.height)
    }
    var pending = if (video == null) 1 else 2
    var image: Bitmap? = null
    var windowReady = false
    fun complete() {
        if (--pending != 0) return
        if (!windowReady || decor.width != width || decor.height != height ||
            activity.isDestroyed || activity.isFinishing
        ) {
            image?.recycle()
            bitmap.recycle()
            return done(null)
        }
        if (bounds != null) overlayVideoSurfaceFrame(bitmap, image, bounds, width, height)
        bitmap.prepareToDraw()
        done(bitmap)
    }
    if (video != null) requestVideoSurfaceCopy(video, handler) { frame -> image = frame; complete() }
    try {
        PixelCopy.request(activity.window, bitmap, { windowReady = it == PixelCopy.SUCCESS; complete() }, handler)
    } catch (_: IllegalArgumentException) {
        complete()
    }
}

private fun allocateCaptureBitmap(activity: Activity, width: Int, height: Int): Bitmap? {
    val lowRam = activity.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
    fun allocate(scale: Double) = try {
        Bitmap.createBitmap(
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
    } catch (_: OutOfMemoryError) {
        null
    }
    val scale = oneTakeCaptureScale(width, height, lowRam)
    return allocate(scale) ?: run {
        val fallback = oneTakeCaptureScale(width, height, true)
        if (fallback >= scale) null else allocate(fallback)
    }
}

private fun overlayVideoSurfaceFrame(
    bitmap: Bitmap,
    frame: Bitmap?,
    bounds: Rect,
    windowWidth: Int,
    windowHeight: Int,
) {
    val canvas = Canvas(bitmap)
    canvas.scale(bitmap.width.toFloat() / windowWidth, bitmap.height.toFloat() / windowHeight)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = BlendMode.DST_OVER }
    if (frame != null) {
        canvas.drawBitmap(frame, null, bounds, paint)
        frame.recycle()
    }
    paint.color = Color.BLACK
    canvas.drawRect(bounds, paint)
}

private fun requestVideoSurfaceCopy(video: SurfaceView, handler: Handler, onReady: (Bitmap?) -> Unit) {
    try {
        val frame = Bitmap.createBitmap(
            (video.width / 2).coerceAtLeast(1),
            (video.height / 2).coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        PixelCopy.request(video, frame, { result ->
            if (result == PixelCopy.SUCCESS) onReady(frame) else {
                frame.recycle()
                onReady(null)
            }
        }, handler)
    } catch (_: IllegalArgumentException) {
        onReady(null)
    } catch (_: OutOfMemoryError) {
        onReady(null)
    }
}

private fun View.videoSurface(): SurfaceView? {
    if (!isShown || width <= 0 || height <= 0) return null
    if (this is SurfaceView && holder.surface.isValid) return this
    if (this is ViewGroup) {
        for (index in 0 until childCount) getChildAt(index).videoSurface()?.let { return it }
    }
    return null
}
