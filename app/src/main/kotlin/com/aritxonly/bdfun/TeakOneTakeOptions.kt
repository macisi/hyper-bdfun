package com.aritxonly.bdfun

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import com.itgsa.animation.sharedview.ViewAnimationConfig
import com.itgsa.animation.sharedview.ViewAnimationExtras
import com.itgsa.animation.sharedview.ViewAnimationListener
import com.itgsa.animation.sharedview.ViewAnimationManager
import java.lang.reflect.Method

internal const val HYPER_ANIM_SCALED_THUMB = 103

internal val HYPER_SCALE_UP_DOWN_PARAM_TYPES: Array<Class<*>> = arrayOf(
    View::class.java,
    Bitmap::class.java,
    Int::class.javaPrimitiveType!!,
    Int::class.javaPrimitiveType!!,
    Int::class.javaPrimitiveType!!,
    Int::class.javaPrimitiveType!!,
    Float::class.javaPrimitiveType!!,
    Handler::class.java,
    Runnable::class.java,
    Runnable::class.java,
    Runnable::class.java,
    Runnable::class.java,
    Int::class.javaPrimitiveType!!,
)

internal enum class OneTakeBackend {
    SHARED_VIEW_KIT,
    HYPER_SCALE_UP_DOWN,
    PLAIN,
}

internal data class ResolvedOneTakeOptions(
    val options: ActivityOptions,
    val bounds: Rect,
    val backend: OneTakeBackend,
)

internal fun selectOneTakeBackend(
    sharedViewSupportedVersion: Int,
    hasHyperScaleUpDown: Boolean,
): OneTakeBackend = when {
    sharedViewSupportedVersion > 0 -> OneTakeBackend.SHARED_VIEW_KIT
    hasHyperScaleUpDown -> OneTakeBackend.HYPER_SCALE_UP_DOWN
    else -> OneTakeBackend.PLAIN
}

private const val OPTIONS_TAG = "TeakOneTake"
private val hyperMethodLock = Any()

@Volatile
private var cachedHyperScaleUpDown: Method? = null

@Volatile
private var hyperScaleUpDownResolved = false

internal fun resolveOneTakeTransitionOptions(
    decor: View,
    card: TeakOneTake.CapturedCard,
    radiusPx: Float,
    foregroundColor: Int,
    trace: (String) -> Unit,
): ResolvedOneTakeOptions? {
    val supportedVersion = runCatching { ViewAnimationManager.isViewAnimationSupported() }.getOrDefault(0)
    if (supportedVersion > 0) {
        val extras = runCatching { ViewAnimationManager.getViewAnimationExtras() }.getOrNull()
        val coordMode = TeakOneTake.parseBoundsCoordinateToken(extras?.get(ViewAnimationExtras.EXTRA_BOUNDS))
        val bounds = if (coordMode == "window") card.windowBounds else card.screenBounds
        val sharedOpts = sharedViewOptions(
            thumb = card.bitmap,
            bounds = bounds,
            radiusPx = radiusPx,
            foregroundColor = foregroundColor,
            supportedVersion = supportedVersion,
            coordMode = coordMode,
            trace = trace,
        )
        if (sharedOpts != null) {
            return ResolvedOneTakeOptions(sharedOpts, bounds, OneTakeBackend.SHARED_VIEW_KIT)
        }
    }

    val hyperMethod = resolveHyperScaleUpDownMethod()
    if (hyperMethod != null) {
        val hyperOpts = hyperScaleUpDownOptions(
            method = hyperMethod,
            decor = decor,
            bounds = card.screenBounds,
            radiusPx = radiusPx,
            foregroundColor = foregroundColor,
            thumb = card.bitmap,
            trace = trace,
        )
        if (hyperOpts != null) {
            return ResolvedOneTakeOptions(hyperOpts, card.screenBounds, OneTakeBackend.HYPER_SCALE_UP_DOWN)
        }
    }

    return null
}

private fun sharedViewOptions(
    thumb: Bitmap,
    bounds: Rect,
    radiusPx: Float,
    foregroundColor: Int,
    supportedVersion: Int,
    coordMode: String,
    trace: (String) -> Unit,
): ActivityOptions? {
    return try {
        val resolvedRadius = TeakOneTake.resolveOneTakeRadiusPx(radiusPx, bounds.width(), bounds.height())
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
        Log.w(OPTIONS_TAG, "创建 SharedView 转场失败", t)
        null
    }
}

private fun hyperScaleUpDownOptions(
    method: Method,
    decor: View,
    bounds: Rect,
    radiusPx: Float,
    foregroundColor: Int,
    thumb: Bitmap,
    trace: (String) -> Unit,
): ActivityOptions? {
    return try {
        val resolvedRadius = TeakOneTake.resolveOneTakeRadiusPx(radiusPx, bounds.width(), bounds.height())
        val handler = Handler(Looper.getMainLooper())
        val opts = method.invoke(
            null,
            decor,
            thumb,
            bounds.left,
            bounds.top,
            resolvedRadius,
            foregroundColor,
            1.0f,
            handler,
            null,
            null,
            null,
            null,
            HYPER_ANIM_SCALED_THUMB,
        ) as? ActivityOptions ?: return null
        trace(
            "path=hyper-scale-up-down requestedType=$HYPER_ANIM_SCALED_THUMB " +
                "returnedType=${opts.toBundle().getInt("android:activity.animType", -1)} " +
                "radiusPx=$resolvedRadius bgColor=$foregroundColor",
        )
        opts
    } catch (t: Throwable) {
        Log.w(OPTIONS_TAG, "创建小米转场失败", t)
        null
    }
}

@SuppressLint("DiscouragedPrivateApi", "PrivateApi")
private fun resolveHyperScaleUpDownMethod(): Method? {
    cachedHyperScaleUpDown?.let { return it }
    if (hyperScaleUpDownResolved) return cachedHyperScaleUpDown
    synchronized(hyperMethodLock) {
        if (hyperScaleUpDownResolved) return cachedHyperScaleUpDown
        val found = runCatching {
            ActivityOptions::class.java
                .getMethod("makeScaleUpDown", *HYPER_SCALE_UP_DOWN_PARAM_TYPES)
                .apply { isAccessible = true }
        }.getOrElse {
            runCatching {
                ActivityOptions::class.java
                    .getDeclaredMethod("makeScaleUpDown", *HYPER_SCALE_UP_DOWN_PARAM_TYPES)
                    .apply { isAccessible = true }
            }.getOrNull()
        }
        cachedHyperScaleUpDown = found
        hyperScaleUpDownResolved = true
        return found
    }
}
