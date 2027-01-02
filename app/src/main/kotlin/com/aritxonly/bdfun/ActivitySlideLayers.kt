package com.aritxonly.bdfun

import android.graphics.Outline
import android.view.RoundedCorner
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec

internal const val SCROLL_TO_TOP_DISPATCHER_TAG = "scroll-top-dispatcher"
internal const val SLIDE_VEIL_TAG = "bdfun.activity-slide-veil"
internal const val SLIDE_SNAPSHOT_TAG = "bdfun.activity-slide-snapshot"

internal data class ActivitySlideTransform(
    val page: Float,
    val backdrop: Float,
    val alpha: Float,
    val dim: Float,
)

internal fun activitySlideTransform(progress: Float): ActivitySlideTransform {
    val p = progress.coerceIn(0f, 1f)
    return ActivitySlideTransform(p, -.25f + .25f * p, .9f + .1f * p, .5f * (1f - p))
}

internal suspend fun animateActivitySlide(
    start: Float,
    end: Float,
    motion: NavSettleSpec,
    render: (Float) -> Unit,
) {
    val spec = when (motion) {
        is NavSettleSpec.Tween -> tween<Float>(motion.durationMillis, easing = motion.easing)
        is NavSettleSpec.Spring -> spring(motion.dampingRatio, motion.stiffness, .0025f)
    }
    animate(start, end, animationSpec = spec) { value, _ -> render(value) }
}

internal fun WindowInsets?.deviceCornerRadiusPx(): Float {
    val insets = this ?: return 0f
    return listOf(
        RoundedCorner.POSITION_TOP_LEFT,
        RoundedCorner.POSITION_TOP_RIGHT,
        RoundedCorner.POSITION_BOTTOM_LEFT,
        RoundedCorner.POSITION_BOTTOM_RIGHT,
    ).maxOf { insets.getRoundedCorner(it)?.radius ?: 0 }.toFloat()
}

/** 同一套几何和压暗分别用于前台预览、来源页接管。 */
internal class SlideLayers(
    private val host: FrameLayout,
    private val front: View,
    internal val back: View,
) {
    private val rtl = host.layoutDirection == View.LAYOUT_DIRECTION_RTL
    private val veil = View(host.context).apply {
        setBackgroundColor(android.graphics.Color.BLACK)
        tag = SLIDE_VEIL_TAG
    }
    private val snapshot = (front as? ImageView)?.apply { tag = SLIDE_SNAPSHOT_TAG }
    private val previousOutline = front.outlineProvider
    private val previousClip = front.clipToOutline
    private val previousAlpha = back.alpha
    private val frontX = front.translationX
    private val backX = back.translationX

    init {
        val radius = host.rootWindowInsets.deviceCornerRadiusPx().takeIf { it > 0f }
            ?: 24f * host.resources.displayMetrics.density
        front.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val extra = kotlin.math.ceil(radius).toInt()
                outline.setRoundRect(
                    if (rtl) -extra else 0,
                    0,
                    view.width + if (rtl) 0 else extra,
                    view.height,
                    radius,
                )
            }
        }
        front.clipToOutline = true
        if (snapshot != null) {
            host.overlay.add(veil)
            host.overlay.add(snapshot)
        } else {
            host.addView(veil, 0, FrameLayout.LayoutParams(-1, -1))
        }
        for (view in listOfNotNull(snapshot, veil)) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(host.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(host.height, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, host.width, host.height)
        }
    }

    fun render(progress: Float) {
        val width = if (rtl) -host.width else host.width
        val transform = activitySlideTransform(progress)
        front.translationX = kotlin.math.round(width * transform.page)
        back.translationX = width * transform.backdrop
        back.alpha = previousAlpha * transform.alpha
        veil.alpha = transform.dim
    }

    fun remove() {
        front.outlineProvider = previousOutline
        front.clipToOutline = previousClip
        front.translationX = frontX
        back.translationX = backX
        back.alpha = previousAlpha
        if (snapshot != null) {
            host.overlay.remove(snapshot)
            host.overlay.remove(veil)
            snapshot.setImageDrawable(null)
        } else {
            host.removeView(veil)
        }
    }
}
