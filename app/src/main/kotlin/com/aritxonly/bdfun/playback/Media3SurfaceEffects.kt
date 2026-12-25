package com.aritxonly.bdfun.playback

import android.annotation.SuppressLint
import android.graphics.RectF
import android.os.Build
import android.view.BlurRegion
import android.view.RoundedRectBlurRegion
import android.view.SurfaceControl
import android.view.SurfaceView
import android.view.View
import androidx.annotation.RequiresApi
import com.aritxonly.bdfun.core.domain.SurfaceBlurRegionSpec
import com.aritxonly.bdfun.core.domain.SurfaceJankTracker
import com.aritxonly.bdfun.core.domain.WindowBoundsRect
import java.util.concurrent.Executor

internal fun applyVideoSurfaceBlurRegions(
    surfaceView: SurfaceView,
    specs: List<SurfaceBlurRegionSpec>,
) {
    if (Build.VERSION.SDK_INT < 37) return
    runCatching { SurfaceBlurApi37.setBlurRegions(surfaceView, specs) }
}

internal fun applyVideoSurfaceHdrHeadroom(
    surfaceView: SurfaceView,
    headroom: Float,
) {
    if (Build.VERSION.SDK_INT < 35) return
    runCatching { SurfaceHdrApi35.setDesiredHdrHeadroom(surfaceView, headroom) }
}

internal fun attachVideoSurfaceJankListener(
    surfaceView: SurfaceView,
    tracker: SurfaceJankTracker,
): (() -> Unit)? {
    if (Build.VERSION.SDK_INT < 37) return null
    if (!SurfaceSdkCheckApi37.isAtLeast37_2()) return null
    return runCatching { SurfaceJankApi37_2.attach(surfaceView, tracker) }.getOrNull()
}

internal fun readViewWindowBounds(view: View): WindowBoundsRect? {
    if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return null
    val loc = IntArray(2)
    view.getLocationInWindow(loc)
    val left = loc[0].toFloat()
    val top = loc[1].toFloat()
    return WindowBoundsRect(
        left = left,
        top = top,
        right = left + view.width.toFloat(),
        bottom = top + view.height.toFloat(),
    )
}

@RequiresApi(37)
private object SurfaceSdkCheckApi37 {
    fun isAtLeast37_2(): Boolean =
        Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2
}

@RequiresApi(37)
private object SurfaceBlurApi37 {
    fun setBlurRegions(surfaceView: SurfaceView, specs: List<SurfaceBlurRegionSpec>) {
        if (specs.isEmpty()) {
            surfaceView.setBlurRegions(emptyList())
            return
        }
        val regions: List<BlurRegion> = specs.map { spec ->
            RoundedRectBlurRegion().apply {
                bounds = RectF(spec.left, spec.top, spec.right, spec.bottom)
                setCornerRadii(spec.toEightFloatRadii())
                blurRadius = spec.blurRadiusPx
                alpha = spec.alpha
            }
        }
        surfaceView.setBlurRegions(regions)
    }
}

@RequiresApi(37)
@SuppressLint("NewApi")
private object SurfaceJankApi37_2 {
    private val inlineExecutor = Executor { runnable -> runnable.run() }

    fun attach(surfaceView: SurfaceView, tracker: SurfaceJankTracker): () -> Unit {
        val registration = surfaceView.registerOnJankDataListener(
            inlineExecutor,
            SurfaceControl.OnJankDataListener { batch ->
                var app = 0
                var composer = 0
                var other = 0
                for (item in batch) {
                    val type = item.jankType
                    when {
                        (type and SurfaceControl.JankData.JANK_APPLICATION) != 0 -> app++
                        (type and SurfaceControl.JankData.JANK_COMPOSER) != 0 -> composer++
                        (type and SurfaceControl.JankData.JANK_OTHER) != 0 -> other++
                    }
                }
                tracker.recordBatch(
                    totalFrames = batch.size,
                    appJankFrames = app,
                    composerJankFrames = composer,
                    otherJankFrames = other,
                )
            },
        )
        return { runCatching { registration.removeAfter(0L) } }
    }
}

@RequiresApi(35)
private object SurfaceHdrApi35 {
    fun setDesiredHdrHeadroom(surfaceView: SurfaceView, headroom: Float) {
        surfaceView.setDesiredHdrHeadroom(headroom)
    }
}
