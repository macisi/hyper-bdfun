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
import com.itgsa.animation.sharedview.ViewAnimationConfig
import com.itgsa.animation.sharedview.ViewAnimationExtras
import com.itgsa.animation.sharedview.ViewAnimationListener
import com.itgsa.animation.sharedview.ViewAnimationManager
import com.itgsa.animation.sharedview.ViewAnimationType
import kotlin.math.roundToInt

/** 优先使用金标联盟 SharedView Kit 卡片转场，不支持时退回系统默认动画。 */
object TeakOneTake {

    private const val TAG = "TeakOneTake"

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
            createRouteIntent(
                activity,
                Route.Video(
                    snapshot.bvid,
                    snapshot.aid,
                    snapshot,
                    fromVideoPage = activity is VideoActivity,
                    seekMs = if (snapshot.extras.startPositionIsExplicit) {
                        snapshot.startPositionMs.coerceAtLeast(1L)
                    } else {
                        0L
                    },
                ),
            )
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
        openWith(
            activity,
            anchor,
            radiusPx,
            foregroundColor,
            fallback,
            onLaunched = activity::finishBrowsingReplacement,
            nativeReturnIntent = if (useNativeReturn && snapshot.current?.returnAnchor != null) {
                { intent ->
                    Intent(intent).apply {
                        VideoBrowsingHandoff.attach(this, snapshot, activity)
                    }
                }
            } else {
                null
            },
        ) { source ->
            Intent(source, VideoActivity::class.java).apply {
                source.intent?.extras?.let { putExtras(it) }
                putExtra("fromVideoPage", true)
                VideoBrowsingHandoff.attach(this, snapshot)
            }
        }
    }

    /** 动态详情也使用同一套 SharedView 转场；起点是整张动态卡片。 */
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

    /** 用官方 SharedView 协议覆盖当前页面的返回转场为系统默认动画（避免错位回缩）。 */
    internal fun overrideReturnToSystem(activity: Activity) {
        val supported = runCatching { ViewAnimationManager.isViewAnimationSupported() }.getOrDefault(0)
        if (supported <= 0) return
        val bundle = ViewAnimationConfig()
            .setBackAnimType(ViewAnimationType.VIEW_ANIM_FOLLOW_SYSTEM)
            .toBundle()
        runCatching {
            ViewAnimationManager.overrideViewAnimationTransition(activity, bundle)
        }.onFailure { error ->
            Log.w(TAG, "覆盖 SharedView 返回转场失败", error)
        }
    }

    private fun openWith(
        context: Context,
        anchor: Rect?,
        radiusPx: Float,
        foregroundColor: Int,
        fallback: () -> Unit,
        onLaunched: () -> Unit = {},
        nativeReturnIntent: ((Intent) -> Intent)? = null,
        intentFor: (Activity) -> Intent,
    ) {
        val activity = findActivity(context)
            ?: return fail("拿不到 Activity（${context.javaClass.simpleName}）", fallback)
        val decor = activity.window?.decorView
        if (decor == null || decor.width <= 0 || decor.height <= 0 || !decor.isAttachedToWindow) {
            return fail("拿不到窗口", fallback)
        }
        if (anchor == null || anchor.width() <= 0 || anchor.height() <= 0) {
            return fail("卡片位置还没算出来", fallback)
        }
        val vendorActivity = activity as? VendorTransitionActivity
        vendorActivity?.syncOneTakeWindowBackground()
        val effectiveBgColor = resolveOneTakeForegroundColor(
            foregroundColor,
            vendorActivity?.oneTakeWindowBackgroundColor() ?: (decor.background as? ColorDrawable)?.color ?: 0,
        )
        captureByPixelCopy(activity, decor, anchor) { card ->
            if (card == null) return@captureByPixelCopy fail("截图失败", fallback)
            if (activity.isFinishing || activity.isDestroyed) {
                card.bitmap.recycle()
                return@captureByPixelCopy
            }
            vendorActivity?.syncOneTakeWindowBackground()
            val intent = intentFor(activity)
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
            val supportedVersion = runCatching { ViewAnimationManager.isViewAnimationSupported() }.getOrDefault(0)
            if (supportedVersion <= 0) {
                trace("path=plain reason=sharedview-unsupported")
                openPublic()
                return@captureByPixelCopy
            }
            val extras = runCatching { ViewAnimationManager.getViewAnimationExtras() }.getOrNull()
            val coordMode = parseBoundsCoordinateToken(extras?.get(ViewAnimationExtras.EXTRA_BOUNDS))
            val bounds = if (coordMode == "window") card.windowBounds else card.screenBounds
            val options = sharedViewOptions(card.bitmap, bounds, radiusPx, effectiveBgColor, supportedVersion, coordMode)
            if (options != null) {
                launch(activity, intent, options, bounds, card.bitmap, openPublic, prepared, afterNativeLaunch)
            } else {
                openPublic()
            }
        }
    }

    private fun launch(
        activity: Activity,
        intent: Intent,
        options: ActivityOptions,
        anchor: Rect,
        bitmap: Bitmap,
        fallback: () -> Unit,
        preparedIntent: Intent = intent,
        onLaunched: () -> Unit,
    ) {
        try {
            val bundle = options.toBundle()
            trace(
                "launch mode=sharedview source=${activity.javaClass.simpleName} " +
                    "target=${intent.component?.className?.substringAfterLast('.')} " +
                    "flags=${intent.flags} anchor=$anchor " +
                    "orientation=${activity.resources.configuration.orientation} " +
                    "smallestWidth=${activity.resources.configuration.smallestScreenWidthDp} " +
                    "requestedOrientation=${activity.requestedOrientation} " +
                    "window=${activity.windowManager.currentWindowMetrics.bounds}",
            )
            activity.startActivity(preparedIntent, bundle)
            onLaunched()
        } catch (error: ActivityNotFoundException) {
            bitmap.recycle()
            fail("系统无法解析转场路由：${error.message}", fallback)
        } catch (error: IllegalArgumentException) {
            bitmap.recycle()
            fail("系统拒绝转场参数：${error.message}", fallback)
        }
    }

    private fun sharedViewOptions(
        thumb: Bitmap,
        bounds: Rect,
        radiusPx: Float,
        foregroundColor: Int,
        supportedVersion: Int,
        coordMode: String,
    ): ActivityOptions? {
        return try {
            val resolvedRadius = resolveOneTakeRadiusPx(radiusPx, bounds.width(), bounds.height())
            val configBundle = ViewAnimationConfig()
                .setColor(foregroundColor)
                .setRadius(resolvedRadius.toFloat())
                .setBounds(bounds)
                .toBundle()
            val listener = object : ViewAnimationListener {
                override fun onAnimationStart(animMode: Int) = Unit
                override fun onAnimationCancel(animMode: Int) = Unit
                override fun onAnimationEnd(animMode: Int) = Unit
            }
            val opts = ViewAnimationManager.makeViewAnimationOptions(
                thumb,
                bounds,
                resolvedRadius.toFloat(),
                configBundle,
                listener,
            ) ?: return null
            trace(
                "path=sharedview kitVersion=${ViewAnimationManager.KIT_VERSION_NAME} " +
                    "platformVersion=${ViewAnimationManager.toVersionString(supportedVersion)} " +
                    "coord=$coordMode radiusPx=$resolvedRadius bgColor=$foregroundColor",
            )
            opts
        } catch (t: Throwable) {
            Log.w(TAG, "创建 SharedView 转场失败", t)
            null
        }
    }

    internal data class CapturedCard(
        val bitmap: Bitmap,
        val screenBounds: Rect,
        val windowBounds: Rect,
    )

    internal data class OneTakeRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
    }

    internal data class OneTakeCaptureBounds(val screenBounds: OneTakeRect, val windowSrc: OneTakeRect)

    internal fun parseBoundsCoordinateToken(boundsMeta: String?): String =
        if (boundsMeta?.contains("window", ignoreCase = true) == true) "window" else "screen"

    internal fun supportsAnimTypeExtra(
        extras: Map<String, String>?,
        key: String,
        animTypeName: String,
    ): Boolean {
        val raw = extras?.get(key) ?: return false
        return raw.contains(animTypeName, ignoreCase = true)
    }

    internal fun resolveOneTakeRadiusPx(radiusPx: Float, widthPx: Int, heightPx: Int): Int {
        if (!radiusPx.isFinite() || radiusPx <= 0f || widthPx <= 0 || heightPx <= 0) return 0
        return radiusPx.roundToInt().coerceIn(0, minOf(widthPx, heightPx) / 2)
    }

    internal fun resolveOneTakeForegroundColor(requestedColor: Int, activityWindowColor: Int): Int =
        if (requestedColor != 0) requestedColor else activityWindowColor

    internal fun computeOneTakeCaptureBounds(
        decorScreenX: Int,
        decorScreenY: Int,
        decorWidth: Int,
        decorHeight: Int,
        decorWindowX: Int,
        decorWindowY: Int,
        anchor: OneTakeRect,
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
                } else {
                    onDone(null)
                }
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
        val visible = Rect(
            resolved.screenBounds.left,
            resolved.screenBounds.top,
            resolved.screenBounds.right,
            resolved.screenBounds.bottom,
        )
        val src = Rect(
            resolved.windowSrc.left,
            resolved.windowSrc.top,
            resolved.windowSrc.right,
            resolved.windowSrc.bottom,
        )
        val bitmap = try {
            Bitmap.createBitmap(src.width(), src.height(), Bitmap.Config.ARGB_8888)
        } catch (t: Throwable) {
            return onDone(null)
        }
        try {
            PixelCopy.request(activity.window, src, bitmap, { result ->
                if (result == PixelCopy.SUCCESS && !activity.isFinishing && !activity.isDestroyed) {
                    onDone(CapturedCard(bitmap, visible, src))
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
        trace("path=plain reason=$reason")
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
}
