package com.aritxonly.bdfun

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec

private val Activity.secureWindow get() = window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
private val Activity.slideRoot get() = findViewById<FrameLayout>(android.R.id.content)
private val Activity.alive get() = !isFinishing && !isDestroyed

internal data class SlidePageCandidate(val tag: Any?, val isCompose: Boolean)

/** 只有一个 ComposeView 时它就是页面；多个 ComposeView 无法判断；无 ComposeView 时只保留单内容兼容路径。 */
internal fun selectSlidePageIndex(candidates: List<SlidePageCandidate>): Int? {
    val pages = candidates.withIndex().filterNot { (_, candidate) ->
        candidate.tag == SCROLL_TO_TOP_DISPATCHER_TAG ||
            candidate.tag == SLIDE_VEIL_TAG ||
            candidate.tag == SLIDE_SNAPSHOT_TAG
    }
    val compose = pages.filter { it.value.isCompose }
    return when {
        compose.size == 1 -> compose.single().index
        compose.isNotEmpty() -> null
        else -> pages.singleOrNull()?.index
    }
}

/** 首页的 MIUI 回顶层和转场临时层不是页面；其余直接子 View 按内容类型交给纯选择函数判断。 */
internal fun FrameLayout.slidePageOrNull(): View? {
    val candidates = (0 until childCount).map { index ->
        val child = getChildAt(index)
        SlidePageCandidate(child.tag, child is ComposeView)
    }
    return selectSlidePageIndex(candidates)?.let(::getChildAt)
}

internal fun shouldExcludeFromSlide(type: Class<*>): Boolean =
    MainActivity::class.java.isAssignableFrom(type) ||
        VideoActivity::class.java.isAssignableFrom(type) ||
        PortraitFeedActivity::class.java.isAssignableFrom(type)

internal fun hasUnsupportedSlideFlags(flags: Int): Boolean =
    (flags and Intent.FLAG_GRANT_READ_URI_PERMISSION.inv()) != 0

/** 只接管普通应用内启动。系统任务栈、带结果的启动和自带动画的入口由调用方负责。 */
internal fun BdFunActivity.launchSlide(intent: Intent, launch: (Intent, Boolean) -> Unit): Boolean {
    val component = intent.component ?: return false
    if (component.packageName != packageName || hasUnsupportedSlideFlags(intent.flags) || !alive ||
        !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
        secureWindow || !AppGraph.settings.animationsEnabled ||
        !android.animation.ValueAnimator.areAnimatorsEnabled()
    ) return false
    val type = runCatching { classLoader.loadClass(component.className) }.getOrNull() ?: return false
    if (!BdFunActivity::class.java.isAssignableFrom(type) || shouldExcludeFromSlide(type)) return false
    val source = slideRoot
    if (!source.isAttachedToWindow || source.width <= 0 || source.height <= 0 || source.slidePageOrNull() == null) {
        return false
    }
    val request = Intent(intent)
    ActivitySlide.attach(this, request)
    launch(request, true)
    return true
}

private class SlideOrigin(source: BdFunActivity) {
    val owner = WeakReference(source)
    val width = source.slideRoot.width
    val height = source.slideRoot.height
}

internal class ActivitySlide private constructor(
    private val activity: BdFunActivity,
    private val origin: SlideOrigin,
) {
    companion object {
        private const val EXTRA = "bdfun.activity.slide"
        private val pending = mutableMapOf<Long, SlideOrigin>()

        fun attach(source: BdFunActivity, intent: Intent) {
            val id = System.nanoTime()
            intent.putExtra(EXTRA, id)
            pending[id] = SlideOrigin(source)
            Handler(Looper.getMainLooper()).postDelayed({ pending.remove(id) }, 4000)
        }

        fun consume(activity: BdFunActivity): ActivitySlide? {
            val id = activity.intent.getLongExtra(EXTRA, 0L)
            if (id == 0L) return null
            activity.intent.removeExtra(EXTRA)
            val origin = pending.remove(id) ?: return null
            if (activity.secureWindow) return null
            return ActivitySlide(activity, origin)
        }
    }

    private val root get() = activity.slideRoot
    private var layers: SlideLayers? = null
    private var animator: Job? = null
    private var background: Drawable? = null
    private var fraction = 0f
    private var closing = false
    private var opened = false
    private var previewing = false
    private var captureId = 0
    private var capturing = false
    private var afterCapture: (() -> Unit)? = null
    private var foreground: Bitmap? = null

    fun open(onFailed: () -> Unit = {}) {
        root.doOnPreDraw {
            if (!activity.alive || closing) {
                onFailed()
                return@doOnPreDraw
            }
            val views = prepare() ?: run {
                onFailed()
                return@doOnPreDraw
            }
            record("open ok target=${activity.javaClass.simpleName}")
            fraction = 1f
            views.render(1f)
            settle(0f, NavMotion.Default.programmatic) {
                opened = true
                reset()
            }
        }
    }

    private fun record(message: String) {
        com.aritxonly.bdfun.data.LogCollector.record("ActivitySlide", message)
    }

    private fun sourceRoot(): FrameLayout? {
        val source = origin.owner.get() ?: return null
        if (!source.alive || source.taskId != activity.taskId || source.secureWindow) return null
        return source.slideRoot.takeIf {
            it.isAttachedToWindow && it.width == root.width && it.height == root.height
        }
    }

    private fun prepare(): SlideLayers? {
        layers?.let { return it }
        val target = activity.javaClass.simpleName
        if (activity.secureWindow) {
            record("prepare null target=$target reason=secure")
            return null
        }
        if (root.width != origin.width || root.height != origin.height) {
            record("prepare null target=$target reason=size root=${root.width}x${root.height} origin=${origin.width}x${origin.height}")
            return null
        }
        val page = root.slidePageOrNull() ?: run {
            record("prepare null target=$target reason=page-null")
            return null
        }
        val parent = sourceRoot() ?: run {
            record("prepare null target=$target reason=sourceRoot-null")
            return null
        }
        val sourcePage = parent.slidePageOrNull() ?: run {
            record("prepare null target=$target reason=sourcePage-null")
            return null
        }
        // 只在转场期间唤醒下层窗口，避免常驻透明窗口让整条返回栈持续绘制。
        background = activity.window.decorView.background
        activity.window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        if (!activity.setTranslucent(true)) {
            record("prepare null target=$target reason=setTranslucent-false")
            activity.window.setBackgroundDrawable(background)
            background = null
            return null
        }
        return SlideLayers(root, page, sourcePage).also { layers = it }
    }

    private fun reset() {
        layers?.let {
            it.remove()
            if (activity.alive) {
                activity.window.setBackgroundDrawable(background)
                activity.setTranslucent(false)
            }
        }
        layers = null
        background = null
        previewing = false
        fraction = 0f
        captureId++
        capturing = false
        afterCapture = null
        foreground?.recycle()
        foreground = null
    }

    fun preview(progress: Float) {
        if (!opened || closing || !AppGraph.settings.predictiveBackEnabled || !AppGraph.settings.animationsEnabled) {
            return
        }
        animator?.cancel()
        val views = prepare() ?: return
        // 请求复制上一帧（未位移的整页），手势期间仍显示真实页面并允许取消。
        if (!previewing && fraction == 0f) {
            record("preview start target=${activity.javaClass.simpleName}")
            val id = ++captureId
            capturing = true
            captureOneTakeWindow(activity) { image ->
                if (id != captureId) {
                    image?.recycle()
                } else {
                    capturing = false
                    val finish = afterCapture
                    afterCapture = null
                    if (finish != null) handOff(image, finish) else {
                        foreground?.recycle()
                        foreground = image
                    }
                }
            }
        }
        previewing = true
        fraction = progress.coerceIn(0f, 1f)
        views.render(fraction)
    }

    fun cancelPreview() {
        if (!previewing || closing) return
        previewing = false
        settle(0f, NavMotion.Default.cancel, ::reset)
    }

    fun close(finish: () -> Unit): Boolean {
        if (closing) return true
        if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            !AppGraph.settings.animationsEnabled || prepare() == null
        ) return false
        closing = true
        animator?.cancel()
        if (capturing) {
            afterCapture = finish
            return true
        }
        val image = foreground
        foreground = null
        if (opened && !previewing && fraction == 0f) {
            captureOneTakeWindow(activity) { handOff(it, finish) }
        } else {
            handOff(image, finish)
        }
        return true
    }

    private fun handOff(image: Bitmap?, finish: () -> Unit) {
        val motion = if (previewing) NavMotion.Default.commit else NavMotion.Default.programmatic
        val source = origin.owner.get()
        if (!activity.alive) {
            image?.recycle()
            return
        }
        val parent = sourceRoot()
        val sourcePage = layers?.back
        if (image == null || activity.secureWindow || source == null || parent == null ||
            !parent.isAttachedToWindow || parent.width != origin.width || parent.height != origin.height ||
            sourcePage == null || sourcePage.parent !== parent || parent.slidePageOrNull() !== sourcePage
        ) {
            image?.recycle()
            reset()
            finish()
            return
        }
        // Overlay 不参与触摸分派。交接后由来源页持有动画，列表恢复焦点即可操作。
        layers?.remove()
        layers = null
        val snapshot = ImageView(parent.context).apply {
            setImageBitmap(image)
            scaleType = ImageView.ScaleType.FIT_XY
        }
        val tail = SlideLayers(parent, snapshot, sourcePage)
        val start = fraction
        tail.render(start)
        val cleaned = AtomicBoolean(false)
        val cleanup = {
            if (cleaned.compareAndSet(false, true)) {
                tail.remove()
                image.recycle()
            }
        }
        val job = source.lifecycleScope.launch(AndroidUiDispatcher.CurrentThread) {
            animateActivitySlide(start, 1f, motion) { tail.render(it) }
        }
        job.invokeOnCompletion {
            if (Looper.myLooper() == Looper.getMainLooper()) cleanup() else Handler(Looper.getMainLooper()).post(cleanup)
        }
        finish()
    }

    private fun settle(end: Float, motion: NavSettleSpec, done: () -> Unit) {
        animator?.cancel()
        animator = activity.lifecycleScope.launch(AndroidUiDispatcher.CurrentThread) {
            animateActivitySlide(fraction, end, motion) { fraction = it; layers?.render(it) }
            done()
        }
    }

    fun dispose() {
        animator?.cancel()
        reset()
    }
}
