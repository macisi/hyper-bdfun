package com.aritxonly.bdfun

import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.View
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.data.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState
import com.aritxonly.bdfun.navigation.createRouteIntent
import java.lang.reflect.Method
import kotlin.math.roundToInt

/** 优先使用厂商卡片转场，不支持时使用系统默认动画。 */
object TeakOneTake {

    private const val TAG = "TeakOneTake"

    /** 带缩略图的启动动画 */
    private const val ANIM_SCALED_THUMB = 103

    @Volatile
    private var method: Method? = null

    @Volatile
    private var resolved = false

    /** release 仅保留转场路径诊断，避免把窗口策略问题误判为路由问题。 */
    private fun trace(message: String) {
        Log.i(TAG, message)
        com.aritxonly.bdfun.data.LogCollector.record(TAG, message)
    }

    /** 起点使用卡片在屏幕坐标系中的矩形及圆角；没有起点时交给普通跳转。 */
    @JvmStatic
    fun openVideo(
        context: Context,
        video: VideoItem,
        anchor: Rect?,
        radiusPx: Float,
        foregroundColor: Int = 0,
        fallback: () -> Unit,
    ) {
        openWith(context, anchor, radiusPx, foregroundColor, fallback) { activity ->
            val snapshot = video.withKnownVideoDimension()
            createRouteIntent(activity, Route.Video(snapshot.bvid, snapshot.aid, snapshot, fromVideoPage = activity is VideoActivity,
                seekMs = if (snapshot.extras.startPositionIsExplicit) snapshot.startPositionMs.coerceAtLeast(1L) else 0L))
        }
    }

    internal fun openBrowsingVideo(
        activity: VideoActivity,
        anchor: Rect?,
        radiusPx: Float,
        snapshot: VideoBrowsingState,
        useNativeReturn: Boolean = false,
        foregroundColor: Int = activity.oneTakeWindowBackgroundColor(),
        fallback: () -> Unit,
    ) {
        openWith(activity, anchor, radiusPx, foregroundColor, fallback,
            onLaunched = activity::finishBrowsingReplacement,
            nativeReturnIntent = if (useNativeReturn && snapshot.current?.returnAnchor != null) {
                { intent -> Intent(intent).apply {
                    VideoBrowsingHandoff.attach(this, snapshot, activity)
                } }
            } else null,
        ) { source ->
            Intent(source, VideoActivity::class.java).apply {
                source.intent?.extras?.let { putExtras(it) }
                VideoBrowsingHandoff.attach(this, snapshot)
            }
        }
    }

    /** 动态详情也使用同一套厂商转场；起点是整张动态卡片。 */
    @JvmStatic
    fun openFeed(
        context: Context,
        dynamic: com.aritxonly.bdfun.data.FeedItem,
        anchor: Rect?,
        radiusPx: Float,
        foregroundColor: Int = 0,
        fallback: () -> Unit,
    ) {
        openWith(context, anchor, radiusPx, foregroundColor, fallback) { activity ->
            createRouteIntent(activity, Route.Feed(dynamic.id, dynamic))
        }
    }

    private fun openWith(
        context: Context, anchor: Rect?, radiusPx: Float, foregroundColor: Int, fallback: () -> Unit,
        onLaunched: () -> Unit = {}, nativeReturnIntent: ((Intent) -> Intent)? = null, intentFor: (Activity) -> Intent,
    ) {
        val activity = findActivity(context) ?: return fail("拿不到 Activity（${context.javaClass.simpleName}）", fallback)
        val decor = activity.window?.decorView
        if (decor == null || decor.width <= 0 || decor.height <= 0 || !decor.isAttachedToWindow) return fail("拿不到窗口", fallback)
        if (anchor == null || anchor.width() <= 0 || anchor.height() <= 0) return fail("卡片位置还没算出来", fallback)
        val vendorActivity = activity as? VendorTransitionActivity
        vendorActivity?.syncOneTakeWindowBackground()
        val effectiveBgColor = resolveOneTakeForegroundColor(
            foregroundColor,
            vendorActivity?.oneTakeWindowBackgroundColor() ?: (decor.background as? ColorDrawable)?.color ?: 0,
        )
        // Compose 卡片没有独立的原生 View，用同一次 PixelCopy 的像素和坐标描述它。
        captureByPixelCopy(activity, decor, anchor) { card ->
            if (card == null) return@captureByPixelCopy fail("截图失败", fallback)
            if (activity.isFinishing || activity.isDestroyed) {
                card.bitmap.recycle()
                return@captureByPixelCopy
            }
            vendorActivity?.syncOneTakeWindowBackground()
            val intent = intentFor(activity)
            val method = resolveMethod()
            val prepared = nativeReturnIntent?.invoke(intent) ?: intent
            val openPublic = {
                card.bitmap.recycle()
                try {
                    activity.startActivity(intent)
                    onLaunched()
                } catch (error: ActivityNotFoundException) {
                    fail("系统无法解析路由：${error.message}", fallback)
                }
            }
            val afterNativeLaunch = if (nativeReturnIntent != null) ({}) else onLaunched
            val xiaomi = method?.let { privateOptions(it, decor, card.screenBounds, radiusPx, effectiveBgColor, card.bitmap) }
            if (xiaomi != null) launch(activity, intent, xiaomi, card.screenBounds, openPublic, prepared, afterNativeLaunch)
            else openPublic()
        }
    }

    private fun launch(
        activity: Activity, intent: Intent, options: ActivityOptions, anchor: Rect, fallback: () -> Unit,
        preparedIntent: Intent = intent, onLaunched: () -> Unit,
    ) {
        try {
            val bundle = options.toBundle()
            trace(
                "launch mode=route-intent source=${activity.javaClass.simpleName} " +
                    "target=${intent.component?.className?.substringAfterLast('.')} " +
                    "animType=${bundle.getInt("android:activity.animType", -1)} flags=${intent.flags} anchor=$anchor " +
                    "orientation=${activity.resources.configuration.orientation} " +
                    "smallestWidth=${activity.resources.configuration.smallestScreenWidthDp} " +
                    "requestedOrientation=${activity.requestedOrientation} " +
                    "window=${activity.windowManager.currentWindowMetrics.bounds}")
            activity.startActivity(preparedIntent, bundle)
            onLaunched()
        } catch (error: ActivityNotFoundException) {
            fail("系统无法解析转场路由：${error.message}", fallback)
        } catch (error: IllegalArgumentException) {
            fail("系统拒绝转场参数：${error.message}", fallback)
        }
    }

    private fun privateOptions(
        m: Method,
        decor: View,
        anchor: Rect,
        radiusPx: Float,
        foregroundColor: Int,
        thumb: Bitmap,
    ): ActivityOptions? {
        try {
            val resolvedRadius = resolveOneTakeRadiusPx(radiusPx, anchor.width(), anchor.height())
            val handler = Handler(Looper.getMainLooper())
            val opts = m.invoke(
                null,
                decor,                          // 只用来取包名
                thumb,                          // 起飞用的截图
                anchor.left, anchor.top,        // 屏幕坐标
                resolvedRadius,                 // 圆角
                foregroundColor,                // 对应官方配置的 bgColor
                1.0f,                           // 按下缩放：1.0 = 不做缩放
                handler,
                null, null, null, null,         // 进出动画回调
                ANIM_SCALED_THUMB,
            ) as? ActivityOptions
            if (opts == null) {
                return null
            }
            trace(
                "path=private requestedType=$ANIM_SCALED_THUMB " +
                    "returnedType=${opts.toBundle().getInt("android:activity.animType", -1)} " +
                    "radiusPx=$resolvedRadius bgColor=$foregroundColor")
            return opts
        } catch (t: Throwable) {
            Log.w(TAG, "创建小米转场失败", t)
            return null
        }
    }

    internal data class CapturedCard(val bitmap: Bitmap, val screenBounds: Rect)

    internal data class OneTakeRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
    }

    internal data class OneTakeCaptureBounds(val screenBounds: OneTakeRect, val windowSrc: OneTakeRect)

    internal fun resolveOneTakeRadiusPx(radiusPx: Float, widthPx: Int, heightPx: Int): Int {
        if (!radiusPx.isFinite() || radiusPx <= 0f || widthPx <= 0 || heightPx <= 0) return 0
        return radiusPx.roundToInt().coerceIn(0, minOf(widthPx, heightPx) / 2)
    }

    internal fun resolveOneTakeForegroundColor(requestedColor: Int, activityWindowColor: Int): Int =
        if (requestedColor != 0) requestedColor else activityWindowColor

    internal fun computeOneTakeCaptureBounds(
        decorScreenX: Int, decorScreenY: Int, decorWidth: Int, decorHeight: Int,
        decorWindowX: Int, decorWindowY: Int, anchor: OneTakeRect,
    ): OneTakeCaptureBounds? {
        if (decorWidth <= 0 || decorHeight <= 0 || anchor.width <= 0 || anchor.height <= 0) return null
        val left = maxOf(decorScreenX, anchor.left)
        val top = maxOf(decorScreenY, anchor.top)
        val right = minOf(decorScreenX + decorWidth, anchor.right)
        val bottom = minOf(decorScreenY + decorHeight, anchor.bottom)
        if (left >= right || top >= bottom) return null
        val visible = OneTakeRect(left, top, right, bottom)
        val dx = decorWindowX - decorScreenX
        val dy = decorWindowY - decorScreenY
        return OneTakeCaptureBounds(visible, OneTakeRect(left + dx, top + dy, right + dx, bottom + dy))
    }

    internal fun captureByPixelCopy(activity: Activity, decor: View, anchor: Rect, onDone: (CapturedCard?) -> Unit) {
        if (!decor.isAttachedToWindow || activity.isFinishing || activity.isDestroyed) return onDone(null)
        if (!decor.isLaidOut || decor.isLayoutRequested) {
            decor.postOnAnimation {
                if (decor.isAttachedToWindow && !activity.isFinishing && !activity.isDestroyed) {
                    captureByPixelCopyNow(activity, decor, anchor, onDone)
                } else onDone(null)
            }
            return
        }
        captureByPixelCopyNow(activity, decor, anchor, onDone)
    }

    private fun captureByPixelCopyNow(activity: Activity, decor: View, anchor: Rect, onDone: (CapturedCard?) -> Unit) {
        val screenLoc = IntArray(2)
        val windowLoc = IntArray(2)
        decor.getLocationOnScreen(screenLoc)
        decor.getLocationInWindow(windowLoc)
        val resolved = computeOneTakeCaptureBounds(
            screenLoc[0], screenLoc[1], decor.width, decor.height, windowLoc[0], windowLoc[1],
            OneTakeRect(anchor.left, anchor.top, anchor.right, anchor.bottom),
        ) ?: return onDone(null)
        val visible = Rect(resolved.screenBounds.left, resolved.screenBounds.top, resolved.screenBounds.right, resolved.screenBounds.bottom)
        val src = Rect(resolved.windowSrc.left, resolved.windowSrc.top, resolved.windowSrc.right, resolved.windowSrc.bottom)
        val bitmap = try {
            Bitmap.createBitmap(src.width(), src.height(), Bitmap.Config.ARGB_8888)
        } catch (t: Throwable) {
            return onDone(null)
        }
        try {
            PixelCopy.request(activity.window, src, bitmap, { result ->
                if (result == PixelCopy.SUCCESS && !activity.isFinishing && !activity.isDestroyed) {
                    onDone(CapturedCard(bitmap, visible))
                } else {
                    bitmap.recycle()
                    if (result != PixelCopy.SUCCESS) Log.w(TAG, "PixelCopy 失败 result=$result")
                    onDone(null)
                }
            }, Handler(Looper.getMainLooper()))
        } catch (t: Throwable) {
            bitmap.recycle()
            Log.w(TAG, "PixelCopy 抛错", t)
            onDone(null)
        }
    }

    /** 任何一个环节不满足就退回普通跳转（只在日志里留一行原因）。 */
    private fun fail(reason: String, fallback: () -> Unit) {
        trace( "path=plain reason=$reason")
        Log.w(TAG, "退回普通跳转：$reason")
        fallback()
    }

    /** Compose 里拿到的 Context 常常被包装过，要一层层剥到底。 */
    internal fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c != null) {
            if (c is Activity) return c
            c = (c as? ContextWrapper)?.baseContext
        }
        return null
    }

    /** 反射拿隐藏接口：先直取，失败再用元反射绕一层。 */
    private fun resolveMethod(): Method? {
        method?.let { return it }
        if (resolved) return method
        synchronized(this) {
            if (resolved) return method
            val params = arrayOf<Class<*>>(
                View::class.java, Bitmap::class.java,
                Int::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!,
                Float::class.javaPrimitiveType!!, Handler::class.java,
                Runnable::class.java, Runnable::class.java,
                Runnable::class.java, Runnable::class.java,
                Int::class.javaPrimitiveType!!,
            )
            var found: Method? = try {
                ActivityOptions::class.java
                    .getDeclaredMethod("makeScaleUpDown", *params)
                    .apply { isAccessible = true }
            } catch (t: Throwable) {
                null
            }
            if (found == null) {
                found = try {
                    val forName = Class::class.java.getDeclaredMethod("forName", String::class.java)
                    val classArray: Class<*> = emptyArray<Class<*>>().javaClass
                    val getDeclared = Class::class.java.getDeclaredMethod(
                        "getDeclaredMethod", String::class.java, classArray,
                    )
                    @Suppress("UNCHECKED_CAST")
                    val cls = forName.invoke(null, "android.app.ActivityOptions") as Class<*>
                    (getDeclared.invoke(cls, "makeScaleUpDown", params) as Method)
                        .apply { isAccessible = true }
                } catch (t: Throwable) {
                    Log.w(TAG, "找不到 makeScaleUpDown", t)
                    null
                }
            }
            method = found
            resolved = true
            return found
        }
    }
}
