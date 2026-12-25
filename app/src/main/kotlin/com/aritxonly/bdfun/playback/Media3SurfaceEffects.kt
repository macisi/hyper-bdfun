package com.aritxonly.bdfun.playback

import android.graphics.RectF
import android.os.Build
import android.view.BlurRegion
import android.view.RoundedRectBlurRegion
import android.view.SurfaceView
import android.view.View
import androidx.annotation.RequiresApi
import com.aritxonly.bdfun.core.domain.SurfaceBlurRegionSpec
import com.aritxonly.bdfun.core.domain.WindowBoundsRect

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

@RequiresApi(35)
private object SurfaceHdrApi35 {
    fun setDesiredHdrHeadroom(surfaceView: SurfaceView, headroom: Float) {
        surfaceView.setDesiredHdrHeadroom(headroom)
    }
}
