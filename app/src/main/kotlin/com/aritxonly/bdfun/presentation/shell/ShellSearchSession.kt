package com.aritxonly.bdfun

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.ui.SearchEditTransition
import com.aritxonly.teakui.chrome.TeakMotion
import com.aritxonly.teakui.search.TeakSearchTransitionDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SearchPageRetentionMs = 30_000L

/**
 * 底栏搜索全屏一镜到底过渡的 8 条并行动画通道，完整保留 Miuix [TeakSearchTransitionDefaults] 曲线。
 *
 * 所有通道由 [ShellSearchSession] 的单一 [Job] + 单调代次统一驱动与取消，避免无追踪协程并发踩踏。
 */
@Stable
internal class BottomSearchMotion {
    val progress = Animatable(0f)
    // 透明度为独立线性时间线，与几何弹簧并行：
    //   遮罩       进入 linear 100ms          / 退出 linear 100ms + 50ms 延迟
    //   容器与搜索栏 进入 linear 100ms + 50ms 延迟 / 退出 linear 100ms
    //   底层页面    进入/退出 linear 150ms
    val maskAlpha = Animatable(0f)
    val contentAlpha = Animatable(0f)
    val underlayAlpha = Animatable(1f)
    // 模糊是独立的 150ms 线性（官方用 ValueAnimator 0→50），不跟弹簧。
    val blurProgress = Animatable(0f)
    // 顶栏 alpha 为 linear(150)，缩放跟主弹簧。
    val topBarAlpha = Animatable(0f)
    // 整页窗口过渡：进入 Fade 300ms + delay 60 + SineEaseInOut，退出 spring(0.99, 0.67)。
    val windowAlpha = Animatable(0f)
    // 底栏单独一条弹簧（0.97 / 0.3），与内容弹簧（0.97 / 0.4）解耦。
    val tabBarProgress = Animatable(0f)

    suspend fun animateOpen() = coroutineScope {
        launch { progress.animateTo(1f, TeakSearchTransitionDefaults.spec()) }
        launch { underlayAlpha.animateTo(0f, tween(TeakSearchTransitionDefaults.UnderlayAlphaMs, easing = LinearEasing)) }
        launch { blurProgress.animateTo(1f, tween(TeakSearchTransitionDefaults.UnderlayBlurMs, easing = LinearEasing)) }
        launch { maskAlpha.animateTo(1f, tween(TeakSearchTransitionDefaults.ChromeFadeMs, easing = LinearEasing)) }
        launch { contentAlpha.animateTo(1f, TeakSearchTransitionDefaults.contentFadeSpec(entering = true)) }
        launch { tabBarProgress.animateTo(1f, TeakSearchTransitionDefaults.tabBarSpec()) }
        launch { windowAlpha.animateTo(1f, TeakSearchTransitionDefaults.windowInSpec()) }
        launch { topBarAlpha.animateTo(1f, tween(TeakSearchTransitionDefaults.UnderlayAlphaMs, easing = LinearEasing)) }
    }

    suspend fun snapOpen() {
        progress.snapTo(1f)
        underlayAlpha.snapTo(0f)
        contentAlpha.snapTo(1f)
        maskAlpha.snapTo(1f)
        tabBarProgress.snapTo(1f)
        blurProgress.snapTo(1f)
        topBarAlpha.snapTo(1f)
        windowAlpha.snapTo(1f)
    }

    suspend fun animateClose(onPrimarySettled: () -> Unit) = coroutineScope {
        launch {
            progress.animateTo(0f, TeakSearchTransitionDefaults.spec())
            onPrimarySettled()
        }
        launch { underlayAlpha.animateTo(1f, tween(TeakSearchTransitionDefaults.UnderlayAlphaMs, easing = LinearEasing)) }
        launch { blurProgress.animateTo(0f, tween(TeakSearchTransitionDefaults.UnderlayBlurMs, easing = LinearEasing)) }
        launch { contentAlpha.animateTo(0f, TeakSearchTransitionDefaults.contentFadeSpec(entering = false)) }
        launch {
            maskAlpha.animateTo(
                0f,
                tween(
                    TeakSearchTransitionDefaults.ChromeFadeMs,
                    delayMillis = TeakSearchTransitionDefaults.ChromeFadeDelayMs,
                    easing = LinearEasing,
                ),
            )
        }
        launch { tabBarProgress.animateTo(0f, TeakSearchTransitionDefaults.tabBarSpec()) }
        launch { windowAlpha.animateTo(0f, TeakSearchTransitionDefaults.windowOutSpec()) }
        launch { topBarAlpha.animateTo(0f, tween(TeakSearchTransitionDefaults.UnderlayAlphaMs, easing = LinearEasing)) }
    }

    suspend fun snapClose() {
        progress.snapTo(0f)
        underlayAlpha.snapTo(1f)
        contentAlpha.snapTo(0f)
        maskAlpha.snapTo(0f)
        tabBarProgress.snapTo(0f)
        blurProgress.snapTo(0f)
        topBarAlpha.snapTo(0f)
        windowAlpha.snapTo(0f)
    }
}

/**
 * 顶栏搜索与底栏搜索共用的单一搜索会话状态机。
 *
 * 统一管理激活态、输入、提交词、结果页返编目标、焦点请求与编辑过渡，
 * 并通过单一 [transitionJob] + 单调 [generation] 守卫所有异步过渡，
 * 确保快速 `open -> close -> open` 时旧 `close()` 绝不会在落地时覆盖新会话状态。
 */
@Stable
internal class ShellSearchSession(
    private val scope: CoroutineScope,
    private val resetChrome: () -> Unit = {},
    private val animationsEnabled: () -> Boolean = { true },
    private val motionEnabled: () -> Boolean = { TeakMotion.enabled },
    val motion: BottomSearchMotion? = null,
    private val onBeforeOpen: () -> Unit = {},
    private val awaitRetentionTimeout: suspend () -> Unit = { delay(SearchPageRetentionMs) },
) {
    var active by mutableStateOf(false)
        private set
    var isClosing by mutableStateOf(false)
        private set
    var retainsSearchPage by mutableStateOf(false)
        private set
    private var retainJob: Job? = null
    private var retentionGeneration: Long = 0L
    private var retentionSessionMid: Long? = null
    var openSeq by mutableIntStateOf(0)
        private set
    var query by mutableStateOf("")
        private set
    var submitted by mutableStateOf<String?>(null)
        private set
    var returnTarget by mutableStateOf<Pair<String, String>?>(null)
        private set
    var hadResults by mutableStateOf(false)
        private set
    var focusRequested by mutableStateOf(false)
        private set
    val editTransition = SearchEditTransition()

    /** 是否处于结果页或从结果页返编态（用于宽屏单行结果顶栏判断）。 */
    val hasResultContext: Boolean
        get() = submitted != null || returnTarget != null

    /** 底栏搜索层在收起弹簧尚未归零时仍需保留绘制。 */
    val overlayVisible: Boolean
        get() = active || (motion?.progress?.value ?: 0f) > 0.001f

    private var transitionJob: Job? = null
    private var generation: Long = 0L

    fun syncSearchPageRetention(visible: Boolean, sessionMid: Long?) {
        if (retentionSessionMid != sessionMid) {
            retentionGeneration++
            retentionSessionMid = sessionMid
            retainJob?.cancel()
            retainJob = null
            retainsSearchPage = false
        }
        if (visible) {
            retentionGeneration++
            retainJob?.cancel()
            retainJob = null
            retainsSearchPage = true
        } else if (retainsSearchPage && retainJob?.isActive != true) {
            val retainGen = ++retentionGeneration
            retainJob = scope.launch {
                awaitRetentionTimeout()
                if (retainGen != retentionGeneration) return@launch
                retainJob = null
                retainsSearchPage = false
            }
        }
    }

    fun open(requestFocus: Boolean = false) {
        val gen = ++generation
        transitionJob?.cancel()
        transitionJob = null
        isClosing = false
        returnTarget = null
        hadResults = false
        focusRequested = requestFocus
        resetChrome()
        onBeforeOpen()
        active = true
        openSeq++
        query = ""
        submitted = null
        editTransition.move(scope, toEditor = false, animate = false)
        val targetMotion = motion ?: return
        transitionJob = scope.launch {
            if (gen != generation) return@launch
            if (animationsEnabled()) targetMotion.animateOpen() else targetMotion.snapOpen()
        }
    }

    fun updateQuery(value: String) {
        query = value
    }

    fun clearQuery() {
        query = ""
    }

    /** 跨入口切换前清空另一条会话残留的草稿与结果词。 */
    fun clearDraft() {
        query = ""
        submitted = null
    }

    fun consumeFocusRequest() {
        focusRequested = false
    }

    fun submit(word: String) {
        if (editTransition.editing) {
            editTransition.move(scope, toEditor = false, animate = false)
        }
        submitted = word
        hadResults = true
        returnTarget = null
        focusRequested = false
    }

    fun openEditor(animate: Boolean = animationsEnabled()) {
        val currentSubmitted = submitted ?: return
        if (!active || isClosing) return
        returnTarget = query to currentSubmitted
        editTransition.move(scope, toEditor = true, animate = animate)
        focusRequested = true
        submitted = null
    }

    fun goBack() {
        val currentSubmitted = submitted
        val target = returnTarget
        when {
            currentSubmitted != null -> {
                editTransition.move(scope, toEditor = false, animate = false)
                query = ""
                submitted = null
            }
            target != null -> {
                editTransition.move(scope, toEditor = false, animate = motionEnabled())
                query = target.first
                submitted = target.second
                hadResults = true
                returnTarget = null
                focusRequested = false
            }
            else -> close()
        }
    }

    /**
     * 顶栏搜索只关闭激活态，保留输入与结果词供淡出动画继续绘制；
     * 底栏搜索在主弹簧归零后再清状态，且仅当 [generation] 仍匹配当前代次时才落盘。
     */
    fun close() {
        if (!active || isClosing) return
        val gen = ++generation
        transitionJob?.cancel()
        transitionJob = null
        returnTarget = null
        focusRequested = false
        val targetMotion = motion
        if (targetMotion == null) {
            active = false
            hadResults = false
            return
        }
        if (animationsEnabled()) {
            isClosing = true
            transitionJob = scope.launch {
                targetMotion.animateClose(
                    onPrimarySettled = { finishAnimatedClose(gen) },
                )
                finishAnimatedClose(gen)
            }
        } else {
            finishImmediateStateReset()
            transitionJob = scope.launch {
                if (gen != generation) return@launch
                targetMotion.snapClose()
            }
        }
    }

    fun closeImmediately() {
        val gen = ++generation
        transitionJob?.cancel()
        transitionJob = null
        finishImmediateStateReset()
        editTransition.move(scope, toEditor = false, animate = false)
        val targetMotion = motion ?: return
        transitionJob = scope.launch {
            if (gen != generation) return@launch
            targetMotion.snapClose()
        }
    }

    fun resetEditTransition() {
        editTransition.move(scope, toEditor = false, animate = false)
    }

    private fun finishAnimatedClose(gen: Long) {
        if (gen != generation) return
        isClosing = false
        active = false
        hadResults = false
        query = ""
        submitted = null
    }

    private fun finishImmediateStateReset() {
        isClosing = false
        active = false
        returnTarget = null
        hadResults = false
        focusRequested = false
        query = ""
        submitted = null
    }
}
