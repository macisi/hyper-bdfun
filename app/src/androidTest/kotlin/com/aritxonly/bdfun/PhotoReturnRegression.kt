package com.aritxonly.bdfun

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Window
import android.view.accessibility.AccessibilityNodeInfo
import com.aritxonly.bdfun.core.model.feed.FeedCounts
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.navigation.createRouteIntent
import java.io.File

/** 普通返回时形变层与缩略图的交接必须连续显示，避免交接时露出底色。 */
internal class PhotoReturnRegression(private val test: Instrumentation) {
    private val results = mutableListOf<String>()

    fun run() {
        val failure = runCatching { verify() }.exceptionOrNull()
        test.finish(
            if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply {
                putString("stream", results.joinToString("\n", prefix = "\n", postfix = "\n") +
                    (failure?.stackTraceToString() ?: "OK: photo return"))
            },
        )
    }

    private fun verify() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val predictiveBack = settings.predictiveBackEnabled
        val animations = settings.animationsEnabled
        val dynamicInfo = settings.photoViewerDynamicInfo
        // 带 @ 的路径会原样传给 Coil，评论和动态的缩略图 URL 构造不再追加 CDN 后缀。
        val image = File.createTempFile("photo-return@", ".png", test.targetContext.cacheDir)
        try {
            test.runOnMainSync {
                settings.predictiveBackEnabled = false
                settings.animationsEnabled = true
                settings.photoViewerDynamicInfo = true
            }
            writeImage(image)
            val uri = image.toURI().toString()
            val failures = verifyComments(uri) + listOfNotNull(runCatching { verifyFeed(uri) }.exceptionOrNull())
            check(failures.isEmpty()) { failures.joinToString("\n") { it.stackTraceToString() } }
        } finally {
            test.runOnMainSync {
                settings.predictiveBackEnabled = predictiveBack
                settings.animationsEnabled = animations
                settings.photoViewerDynamicInfo = dynamicInfo
            }
            image.delete()
        }
    }

    private fun writeImage(file: File) {
        val bitmap = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(24, 94, 255))
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun verifyComments(image: String): List<Throwable> {
        val failures = mutableListOf<Throwable>()
        val intent = Intent(test.targetContext, SettingsActivity::class.java)
        withActivity(intent) { activity ->
            for ((name, fullscreen) in listOf("全屏楼中楼" to true, "普通评论" to null, "半屏楼中楼" to false)) {
                runCatching {
                    test.runOnMainSync { showPhotoTestRows(activity as SettingsActivity, image, fullscreen) }
                    test.waitForIdleSync()
                    verifyReturn(name, activity, "查看评论图片 1/1", separateWindow = fullscreen == false)
                }.exceptionOrNull()?.let(failures::add)
            }
        }
        return failures
    }

    private fun verifyFeed(image: String) {
        val item = FeedItem(
            id = "0", author = FeedItemAuthor("bdFun", "", 0L), time = "", text = "动态详情",
            images = listOf(image), video = null, counts = FeedCounts(0, 0, 0),
            imageAspectRatios = mapOf(image to 1.5),
        )
        withActivity(createRouteIntent(test.targetContext, Route.Feed(item.id, item))) { activity ->
            verifyReturn("动态详情", activity, "查看图片 1/1", separateWindow = false)
        }
    }

    private fun withActivity(intent: Intent, block: (Activity) -> Unit) {
        val activity = test.startActivitySync(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        try {
            block(activity)
        } finally {
            test.runOnMainSync { activity.finish() }
            test.waitForIdleSync()
        }
    }

    private fun verifyReturn(name: String, activity: Activity, thumbnail: String, separateWindow: Boolean) {
        val trials = if (separateWindow) 8 else 4
        val gaps = mutableListOf<Int>()
        repeat(trials) { trial ->
            val attempt = "$name 第 ${trial + 1} 次"
            val bounds = awaitThumbnail(activity, thumbnail, attempt)
            tap(bounds)
            awaitViewer(attempt)
            val frames = if (separateWindow) captureDisplay(activity, bounds) else captureWindow(activity.window, bounds)
            val returned = frames.indexOfFirst { it }
            check(frames.size >= 8 && returned >= 0 && frames.last()) { "$attempt 返回缺少有效帧：$frames" }
            val emptyFrames = frames.drop(returned).count { !it }
            gaps += emptyFrames
            check(findBounds("旋转图片") == null) { "$attempt 返回后查看器仍然打开" }
        }
        results += "$name $trials 次返回，露底帧数 $gaps"
        check(gaps.all { it == 0 }) { "$name 返回缩略图时出现了露底帧：$gaps" }
    }

    private fun awaitThumbnail(activity: Activity, label: String, attempt: String): Rect {
        val deadline = SystemClock.uptimeMillis() + 8_000L
        while (SystemClock.uptimeMillis() < deadline) {
            var focused = false
            test.runOnMainSync { focused = activity.hasWindowFocus() }
            val bounds = if (focused) test.uiAutomation.rootInActiveWindow?.let { findNode(it, label)?.screenBounds() } else null
            if (bounds != null && screenshotHasImage(bounds)) return bounds
            SystemClock.sleep(50L)
        }
        error("$attempt 缩略图没有显示测试图片：$label")
    }

    private fun awaitViewer(attempt: String) {
        val deadline = SystemClock.uptimeMillis() + 8_000L
        while (SystemClock.uptimeMillis() < deadline) {
            if (findBounds("旋转图片") != null) return
            SystemClock.sleep(50L)
        }
        error("$attempt 打开后未找到旋转图片控件")
    }

    private fun findBounds(label: String): Rect? {
        val roots = listOfNotNull(test.uiAutomation.rootInActiveWindow) + test.uiAutomation.windows.mapNotNull { it.root }
        val node = roots.firstNotNullOfOrNull { findNode(it, label) } ?: return null
        return node.screenBounds()
    }

    private fun AccessibilityNodeInfo.screenBounds(): Rect? = Rect().also(::getBoundsInScreen).takeUnless { it.isEmpty }

    private fun findNode(node: AccessibilityNodeInfo, label: String): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && node.contentDescription?.toString() == label) return node
        return (0 until node.childCount).firstNotNullOfOrNull { index -> node.getChild(index)?.let { findNode(it, label) } }
    }

    private fun tap(bounds: Rect) {
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, bounds.exactCenterX(), bounds.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                check(test.uiAutomation.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
        }
    }

    private fun captureWindow(window: Window, screenBounds: Rect): List<Boolean> {
        lateinit var capture: ThumbnailFrameCapture
        test.runOnMainSync {
            val origin = IntArray(2).also(window.decorView::getLocationOnScreen)
            val x = screenBounds.centerX() - origin[0]
            val y = screenBounds.centerY() - origin[1]
            capture = ThumbnailFrameCapture(window, Rect(x - 2, y - 2, x + 2, y + 2))
            capture.start()
        }
        try {
            test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            SystemClock.sleep(CaptureDurationMs)
        } finally {
            test.runOnMainSync { capture.stop() }
        }
        return capture.frames.toList()
    }

    private fun captureDisplay(activity: Activity, bounds: Rect): List<Boolean> {
        test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        val deadline = SystemClock.uptimeMillis() + CaptureDurationMs
        val frames = buildList {
            // 半屏楼中楼的查看器是 Dialog，窗口内 PixelCopy 不包含另一层 Surface。
            while (SystemClock.uptimeMillis() < deadline) add(screenshotHasImage(bounds))
        }
        test.runOnMainSync { check(!activity.isFinishing && !activity.isDestroyed) }
        return frames
    }

    private fun screenshotHasImage(bounds: Rect): Boolean {
        val screenshot = checkNotNull(test.uiAutomation.takeScreenshot())
        try {
            return isImageBlue(screenshot.getPixel(bounds.centerX(), bounds.centerY()))
        } finally {
            screenshot.recycle()
        }
    }
}

private class ThumbnailFrameCapture(private val window: Window, private val region: Rect) : Choreographer.FrameCallback {
    private val choreographer = Choreographer.getInstance()
    private val main = Handler(Looper.getMainLooper())
    private val pixels = Bitmap.createBitmap(region.width(), region.height(), Bitmap.Config.ARGB_8888)
    private var active = false
    private var copying = false
    val frames = mutableListOf<Boolean>()

    fun start() {
        active = true
        choreographer.postFrameCallback(this)
    }

    fun stop() {
        active = false
        choreographer.removeFrameCallback(this)
        if (!copying) pixels.recycle()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!active) return
        choreographer.postFrameCallback(this)
        if (copying) return
        copying = true
        PixelCopy.request(window, region, pixels, { result ->
            copying = false
            if (!active) {
                pixels.recycle()
            } else if (result == PixelCopy.SUCCESS) {
                frames += isImageBlue(pixels.getPixel(region.width() / 2, region.height() / 2))
            }
        }, main)
    }
}

private const val CaptureDurationMs = 850L

private fun isImageBlue(color: Int): Boolean {
    val blue = Color.blue(color)
    return blue > 160 && blue - Color.red(color) > 55 && blue - Color.green(color) > 50
}
