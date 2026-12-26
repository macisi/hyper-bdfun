package com.aritxonly.bdfun.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * Telegram 式的一次性位图形变层。
 *
 * 只做一件事：用一张已经在内存里的缩略图 bitmap，按 [photoMorphFrame] 的
 * 「裁剪框 + 图片倍率」从卡片矩形展开到全屏，或从全屏缩回卡片。
 * 所有帧只改 Canvas 的 clip/matrix，不触发 Compose 组合、不加载图片。
 */
internal class PhotoMorphView(context: Context) : View(context) {

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shaderMatrix = Matrix()
    private val clipRect = RectF()
    private var bitmapShader: BitmapShader? = null

    private var bitmap: Bitmap? = null
    private var origin = RectF()
    private var visibleClip: RectF? = null
    private var originRadius = 0f
    private var imageAspect = 1f
    private var progress = 0f
    private var startOffsetY = 0f
    private var startDim = 1f
    private var animator: ValueAnimator? = null
    private var pendingStart: (() -> Unit)? = null
    private var generation = 0

    var onProgress: ((Float) -> Unit)? = null
    var onFinished: (() -> Unit)? = null
    private var fadeEndAction: (() -> Unit)? = null

    init {
        // 形变期间每帧 invalidate，若强制 LAYER_TYPE_HARDWARE 会导致每帧重建整屏离屏纹理；
        // 仅在末期纯 alpha 淡出时由 fadeOut().withLayer() 启用硬件层。
        // 空闲时保持 INVISIBLE（不参与绘制、触摸和无障碍），避免开/关触发重排。
        visibility = INVISIBLE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
    }

    fun start(
        bitmap: Bitmap,
        origin: Rect,
        originRadiusPx: Float,
        open: Boolean,
        startFrom: Float = if (open) 0f else 1f,
        durationMs: Long = if (open) PhotoViewerMotion.OpenDurationMs else PhotoViewerMotion.CloseDurationMs,
        /** 跟手拖动后再关闭：起始帧要带上这段位移，否则会从手指位置"跳"回屏幕中心。 */
        dragOffsetY: Float = 0f,
        /** 关闭时黑底从拖动后的透明度接着淡出，避免先闪回全黑。 */
        startDim: Float = 1f,
        /** 缩略图在滚动视口中的可见裁剪框；未裁切时传 null。 */
        visibleClip: Rect? = null,
    ) {
        val gen = ++generation
        animator?.cancel()
        animate().cancel()
        alpha = 1f
        visibility = VISIBLE
        fadeEndAction = null
        // 动画期间主动请求高刷，并在父窗口仍处于 1Hz/60Hz 省电限帧时立即解锁。
        runCatching {
            requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
            val root = rootView
            if (root != null && root.requestedFrameRate > 0f) root.requestedFrameRate = 0f
        }
        if (this.bitmap !== bitmap) {
            this.bitmap = bitmap
            bitmapShader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            paint.shader = bitmapShader
        }
        this.origin.set(origin)
        this.visibleClip = visibleClip?.takeIf { !it.isEmpty }?.let { RectF(it) }
        this.originRadius = originRadiusPx
        this.startOffsetY = dragOffsetY
        this.startDim = startDim.coerceIn(0f, 1f)
        this.imageAspect = if (bitmap.height > 0) bitmap.width.toFloat() / bitmap.height else 1f
        progress = startFrom
        invalidate()
        val begin = {
            animator = createMorphAnimator(gen, open, startFrom, durationMs)
            pendingStart = null
        }
        // AndroidView 的 factory 里 View 还没有测量，直接 start 可能整段动画在首次绘制前就跑完，
        // 看起来就是"没有动画"。预热点只有 1dp，等它真正铺满窗口再开始。
        if (width >= 64 && height >= 64) {
            begin()
        } else {
            pendingStart = begin
            post {
                if (width >= 64 && height >= 64) pendingStart?.invoke()
            }
        }
    }

    private fun createMorphAnimator(
        gen: Int,
        open: Boolean,
        startFrom: Float,
        durationMs: Long,
    ): ValueAnimator {
        val target = if (open) 1f else 0f
        return ValueAnimator.ofFloat(startFrom, target).apply {
            duration = durationMs
            // 与搜索一镜到底同一套弹簧速度曲线；不是旧的 AccelerateDecelerate。
            interpolator = SpringMorphInterpolator(durationMs)
            var canceled = false
            addUpdateListener {
                progress = it.animatedValue as Float
                onProgress?.invoke(progress)
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    canceled = true
                }

                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // 插值在末帧理论上会落到目标，这里再钉一次，避免阈值造成尾帧跳动。
                    // 被新动画打断时不能钉，否则会把新起点瞬间拉到旧终点。
                    if (!canceled && gen == generation) {
                        progress = target
                        onProgress?.invoke(progress)
                        invalidate()
                        // 等最终进度 1.0/0.0 这一帧先完成绘制，再通知 Compose 挂载落位层，
                        // 避免动画末帧被落位层首次组合拖慢。
                        postOnAnimation {
                            if (!canceled && gen == generation) onFinished?.invoke()
                        }
                    }
                }
            })
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w >= 64 && h >= 64) pendingStart?.invoke()
    }

    /** 原图已经画出来后，淡出盖层再交给 Compose，避免中间闪一帧空。 */
    fun fadeOut(durationMs: Long = 84L, onEnd: () -> Unit) {
        if (fadeEndAction != null) return
        fadeEndAction = onEnd
        animate()
            .alpha(0f)
            .withLayer()
            .setDuration(durationMs)
            .withEndAction {
                val end = fadeEndAction
                fadeEndAction = null
                end?.invoke()
            }
            .start()
    }

    fun clearImage() {
        pendingStart = null
        bitmap = null
        bitmapShader = null
        visibleClip = null
        paint.shader = null
        runCatching { requestedFrameRate = 0f }
        visibility = INVISIBLE
    }

    fun cancel() {
        generation++
        animator?.cancel()
        animator = null
        animate().cancel()
        fadeEndAction = null
        clearImage()
    }

    override fun onDetachedFromWindow() {
        cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val source = bitmap ?: return
        if (!canvas.isHardwareAccelerated && source.config == Bitmap.Config.HARDWARE) return
        val width = width.toFloat()
        val height = height.toFloat()
        if (width <= 0f || height <= 0f) return

        // 黑底随进度淡入/淡出；关闭时从拖动后的透明度接着走，避免瞬间闪回全黑。
        val dim = (progress.coerceIn(0f, 1f) * startDim * 255f).toInt().coerceIn(0, 255)
        if (dim > 0) canvas.drawColor(Color.argb(dim, 0, 0, 0))

        val morph = photoMorphFrame(
            progress = progress.coerceIn(0f, 1f),
            origin = PhotoMorphRect(origin.left, origin.top, origin.right, origin.bottom),
            screenWidth = width,
            screenHeight = height,
            imageAspect = imageAspect,
            originRadius = originRadius,
            visibleClip = visibleClip?.let { PhotoMorphRect(it.left, it.top, it.right, it.bottom) },
        )
        // 关闭动画从手指拖到的位置开始：位移随进度线性收回，末帧正好落回缩略图。
        val dragOffset = startOffsetY * progress.coerceIn(0f, 1f)
        clipRect.set(
            morph.clipLeft,
            morph.clipTop + dragOffset,
            morph.clipLeft + morph.clipWidth,
            morph.clipTop + morph.clipHeight + dragOffset,
        )
        val shader = bitmapShader ?: return
        val drawWidth = morph.imageWidth * morph.imageScale
        val drawHeight = morph.imageHeight * morph.imageScale
        val left = morph.imageCenterX - drawWidth / 2f
        val top = morph.imageCenterY - drawHeight / 2f + dragOffset
        shaderMatrix.setScale(
            drawWidth / source.width.coerceAtLeast(1),
            drawHeight / source.height.coerceAtLeast(1),
        )
        shaderMatrix.postTranslate(left, top)
        shader.setLocalMatrix(shaderMatrix)
        if (morph.cornerRadius <= 0.5f) {
            canvas.drawRect(clipRect, paint)
        } else {
            canvas.drawRoundRect(clipRect, morph.cornerRadius, morph.cornerRadius, paint)
        }
    }

    internal companion object {
        /**
         * 搜索一镜到底的弹簧（阻尼 0.97 / 响应 0.4s）归一化成 ValueAnimator 的 0..1 插值。
         * 曲线与归一化逻辑在 [PhotoViewerMotion]，这里只做时间映射。
         */
        class SpringMorphInterpolator(private val durationMs: Long) : android.view.animation.Interpolator {
            override fun getInterpolation(input: Float): Float =
                PhotoViewerMotion.progressAt(input * durationMs, durationMs)
        }
    }
}
