package com.aritxonly.bdfun

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.graphics.Rect
import com.aritxonly.bdfun.feature.video.application.RetainedVideoParentPort
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingTransitionPort
import com.aritxonly.bdfun.feature.video.application.VideoViewportMetrics
import java.lang.ref.WeakReference

internal class AndroidRetainedVideoParent(
    private val childRef: WeakReference<VideoActivity>,
    parent: VideoActivity,
) : RetainedVideoParentPort {
    private val parentRef = WeakReference(parent)

    override val isAlive: Boolean
        get() = parentRef.get()?.let { !it.isFinishing && !it.isDestroyed } == true

    override val currentKey: String?
        get() = parentRef.get()?.browsing?.session?.currentKey

    override fun restoreAndReveal(snapshot: VideoBrowsingState): Boolean {
        val parent = parentRef.get()?.takeUnless { it.isFinishing || it.isDestroyed } ?: return false
        val child = childRef.get()?.takeUnless { it.isFinishing || it.isDestroyed } ?: return false
        parent.browsing.session.restore(snapshot)
        // 厂商在恢复父页焦点前就开始合成退出动画。
        parent.syncOneTakeWindowBackground()
        child.pauseForExit()
        child.finish()
        return true
    }

    override fun discardSilently() {
        // 迭代摘除并关闭整条保留父页链，避免深层链触发递归栈开销。
        var next: RetainedVideoParentPort? = this
        while (next != null) {
            val current = next as? AndroidRetainedVideoParent
            if (current == null) {
                next.discardSilently()
                break
            }
            val parent = current.parentRef.get()?.takeUnless { it.isDestroyed } ?: break
            next = parent.browsing.session.detachRetainedParent()
            if (!parent.isFinishing) {
                parent.pauseForExit()
                parent.finishWithoutVendorTransition()
            }
        }
    }
}

internal fun VideoActivity.finishBrowsingReplacement() {
    browsing.session.discardRetainedParents()
    pauseForExit()
    finishWithoutVendorTransition()
}

internal class AndroidVideoBrowsingTransitionAdapter(
    private val activity: VideoActivity?,
    private val anchorBounds: () -> Rect?,
    private val radiusPx: () -> Float,
    private val onPauseForInPlace: () -> Unit,
    private val onPauseBeforeTransition: () -> Unit,
    private val onExitRootPage: () -> Unit,
) : VideoBrowsingTransitionPort {
    override val canRunTransition: Boolean
        get() = activity != null && !activity.isInPictureInPictureMode && !activity.isFinishing

    override fun currentViewport(): VideoViewportMetrics {
        val host = activity ?: return VideoViewportMetrics(rotation = -1, width = 0, height = 0)
        val bounds = host.windowManager.currentWindowMetrics.bounds
        return VideoViewportMetrics(
            rotation = host.display?.rotation ?: -1,
            width = bounds.width(),
            height = bounds.height(),
        )
    }

    override fun openBrowsingChild(
        snapshot: VideoBrowsingState,
        useNativeReturn: Boolean,
        fromPlaybackEnd: Boolean,
        onFallback: () -> Unit,
    ) {
        val host = activity
        if (host == null) {
            onFallback()
            return
        }
        val foreground = if (fromPlaybackEnd) Color.BLACK else host.oneTakeWindowBackgroundColor()
        TeakOneTake.openBrowsingVideo(
            activity = host,
            anchor = anchorBounds(),
            radiusPx = radiusPx(),
            snapshot = snapshot,
            useNativeReturn = useNativeReturn,
            foregroundColor = foreground,
            fallback = {
                if (!host.isFinishing) onFallback()
            },
        )
    }

    override fun launchReplacement(snapshot: VideoBrowsingState): Boolean {
        val host = activity ?: return false
        val destination = VideoBrowsingHandoff.createIntent(host, snapshot)
        return try {
            host.startActivity(destination)
            host.finishBrowsingReplacement()
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    override fun pauseForInPlaceSwitch() = onPauseForInPlace()

    override fun pauseBeforeTransition() = onPauseBeforeTransition()

    override fun exitRootPage() = onExitRootPage()
}
