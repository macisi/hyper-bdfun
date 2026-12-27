package com.aritxonly.bdfun.ui

import android.os.Handler
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalView

@Composable
internal fun Modifier.photoViewerThumb(images: List<String>, index: Int): Modifier {
    val viewer = LocalPhotoViewer.current
    val owner = LocalView.current
    return drawWithContent {
        // 在绘制阶段隐藏正被查看器接管的缩略图及其底色，避免重影和列表重组。
        if (!viewer.isThumbHidden(owner, images, index)) {
            drawContent()
            viewer.onThumbDrawn(owner, images, index)
        }
    }
}

internal class PhotoThumb(
    val owner: View,
    private val images: List<String>,
    private val index: Int,
) {
    fun matches(owner: View, images: List<String>, index: Int): Boolean =
        this.owner === owner && this.images === images && this.index == index
}

internal class PhotoThumbHandoff(
    val thumb: PhotoThumb,
    private val handler: Handler,
    private val onComplete: () -> Unit,
) {
    private var pending = true
    private var drawn = false
    private var observer: ViewTreeObserver? = null
    private val finish = Runnable {
        if (pending) {
            cancel()
            onComplete()
        }
    }

    private val awaitCommit = Runnable {
        val owner = thumb.owner
        val tree = owner.viewTreeObserver
        if (owner.isAttachedToWindow && tree.isAlive) {
            observer = tree
            tree.registerFrameCommitCallback(finish)
            // 当前帧可能已收集完回调，确保源窗口再提交一帧已经恢复的缩略图。
            owner.invalidate()
        } else {
            finish.run()
        }
    }

    init {
        // 缩略图已被回收或窗口停止绘制时，不能一直挡住底页。
        handler.postDelayed(finish, ThumbFrameTimeoutMs)
    }

    fun onDrawn() {
        if (drawn || !pending) return
        drawn = true
        handler.post(awaitCommit)
    }

    fun cancel() {
        pending = false
        handler.removeCallbacks(awaitCommit)
        handler.removeCallbacks(finish)
        observer?.takeIf { it.isAlive }?.unregisterFrameCommitCallback(finish)
        observer = null
    }
}

private const val ThumbFrameTimeoutMs = 250L
