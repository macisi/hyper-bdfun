package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.feature.comment.application.CommentThreadSessionState
import com.aritxonly.teakui.chrome.TeakMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Stable
internal class ThreadMotion(visible: Boolean) : State<Float> {
    override var value by mutableFloatStateOf(if (visible) 1f else 0f)
        private set
    var dragging by mutableStateOf(false)
        private set
    var revision by mutableIntStateOf(0)
        private set
    private var origin = 1f

    fun preview(distance: Float) {
        if (!dragging) origin = value
        dragging = true
        value = origin * (1f - distance.coerceIn(0f, 1f))
    }

    fun release() {
        if (dragging) {
            dragging = false
            revision++
        }
    }

    fun reset() {
        dragging = false
        value = 1f
        revision++
    }

    suspend fun settle(visible: Boolean, enabled: Boolean) {
        val end = if (visible) 1f else 0f
        if (!enabled || value == end) {
            value = end
            return
        }
        val duration = ((if (visible) 300 else 240) * kotlin.math.sqrt(kotlin.math.abs(end - value))).toInt()
        val curve = if (visible) CubicBezierEasing(.2f, .72f, .28f, 1f)
            else CubicBezierEasing(.26f, .08f, .3f, 1f)
        animate(value, end, animationSpec = tween(duration.coerceAtLeast(90), easing = curve)) { v, _ ->
            if (!dragging) value = v
        }
    }
}

@Composable
internal fun rememberCommentThreadProgress(visible: Boolean, animationsEnabled: Boolean = TeakMotion.enabled): ThreadMotion {
    val motion = remember { ThreadMotion(visible) }
    LaunchedEffect(visible, animationsEnabled, motion.dragging, motion.revision) {
        if ((!visible || !animationsEnabled) && motion.dragging) {
            motion.release()
            return@LaunchedEffect
        }
        if (!motion.dragging) motion.settle(visible, animationsEnabled)
    }
    return motion
}

/** 展开窗口继续跟随播放器底边。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommentThreadSheet(
    thread: CommentThreadSessionState,
    target: CommentItem,
    viewport: CommentThreadViewport,
    navigation: CommentThreadNavigation,
    runtime: CommentPageRuntime,
    /** 和主评论区同一套左右留白：视频详情是平铺列表（4dp），其它入口 12dp。 */
    flatList: Boolean = false,
    animationsEnabled: Boolean = true,
    fullscreenProgress: ThreadMotion? = null,
) {
    val transient = remember(runtime.session, target.rpid) { CommentThreadPresentationStateHolder() }
    val listState = rememberLazyListState()
    val flash: (Long) -> Unit = { rpid ->
        transient.flashRpid = rpid
        transient.flashSeq++
        runtime.scope.launch {
            delay(900)
            if (transient.flashRpid == rpid) transient.flashRpid = 0L
        }
    }
    val page = LocalVideoPageState.current
    val navBottom = rememberNavigationBarBottom()
    // 只有输入法真的占了高度才算「键盘弹起」：部分 ROM/模拟器会报 isImeVisible=true 但 inset 为 0，
    // 这时若按键盘态去掉导航栏留白，输入框会压到导航栏底下（楼中楼改成页内覆盖层后尤其明显）。
    val imeVisible = WindowInsets.isImeVisible &&
        WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val overlayHost = LocalCommentThreadOverlayHost.current
    val mount = remember { CommentThreadMountStateHolder() }
    LaunchedEffect(Unit) { mount.mounted = true }
    val motion = fullscreenProgress ?: rememberCommentThreadProgress(thread.visible && mount.mounted, animationsEnabled)
    val progress = motion.value
    // 让玻璃采样层保持到楼中楼完全移出可见区域（内嵌弹层不修改宿主页面可见标记）。
    SideEffect {
        if (runtime.bindHostComposer) page.commentThreadVisible = thread.visible || progress > 0.005f
        overlayHost?.backdropProgress = progress
    }
    DisposableEffect(page, overlayHost, runtime.bindHostComposer) {
        onDispose {
            if (runtime.bindHostComposer) page.commentThreadVisible = false
            overlayHost?.backdropProgress = 0f
        }
    }
    if (!thread.visible && progress <= 0.005f) return
    val preview = animationsEnabled && com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.predictiveBackEnabled
    FingerBackHandler(
        enabled = !page.replyEditing && page.replyTarget.name == null,
        onPreview = { if (preview && thread.visible) motion.preview(it) },
        onCancel = motion::release,
        onCommit = {
            motion.release()
            if (thread.visible) {
                transient.consumedFocusRpid = 0L
                navigation.onDismiss()
            }
        },
    )
    val connection = rememberCommentThreadCollapseConnection(page)
    CommentThreadEffects(runtime.session, transient, listState, flash, thread, target, navigation)
    // 展开页里的根评论、回复行共用同一个高亮目标；定位失败时也能退化到根评论。
    CompositionLocalProvider(
        LocalCommentParticles provides runtime.menu.particle,
        LocalCommentFlashTarget provides CommentFlashTarget(transient.flashRpid, transient.flashSeq),
    ) {
        CommentThreadDialog(
            runtime = runtime,
            content = ThreadSheetContent(
                comment = target,
                allReplies = thread.replies,
                extraCount = thread.localCount,
                loading = thread.loading,
                end = thread.end,
                sortHot = thread.sortHot,
            ),
            layout = ThreadSheetLayout(progress, viewport.minTopPx, viewport.playerBottomDp, viewport.paneWidth,
                imeVisible, navBottom, flatList, viewport.centerContentWidth),
            transient = transient,
            listState = listState,
            playerCollapseConnection = connection,
            callbacks = ThreadSheetCallbacks({
                transient.consumedFocusRpid = 0L
                navigation.onDismiss()
            }, navigation.onToggleSort, runtime.session::toggleLike),
            animationsEnabled = animationsEnabled,
        )
    }
}
