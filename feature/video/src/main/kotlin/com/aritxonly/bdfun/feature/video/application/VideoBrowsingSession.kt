package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VideoViewportMetrics(
    val rotation: Int,
    val width: Int,
    val height: Int,
)

data class VideoReturnAnchor(
    val sourceKey: String,
    val viewport: VideoViewportMetrics,
    val firstItem: Int,
    val itemOffset: Int,
) {
    internal fun matchesViewport(current: VideoViewportMetrics): Boolean = viewport == current
}

data class VideoVisit(
    val video: VideoItem, val visitedAtMs: Long, val forceAutoPlay: Boolean,
    val returnAnchor: VideoReturnAnchor? = null,
) {
    val key get() = video.bvid.ifBlank { "av${video.aid}" }
}

data class VideoBrowsingState(
    val visits: List<VideoVisit> = emptyList(),
    val backStack: List<VideoVisit> = emptyList(),
    val restoredAnchor: VideoReturnAnchor? = null,
    val rootOpenedFromPlayer: Boolean = false,
    val rootSeasonId: Long = 0L,
) {
    val current get() = backStack.lastOrNull()
}

/** 被厂商一镜到底转场保留的父播放页接缝；纯 Kotlin 契约，平台实现持有 WeakReference。 */
interface RetainedVideoParentPort {
    val isAlive: Boolean
    val currentKey: String?
    fun restoreAndReveal(snapshot: VideoBrowsingState): Boolean
    fun discardSilently()
}

/** 视频浏览栈与宿主转场/退出的唯一接缝；生产接 Android 适配器，JVM 测试接假实现。 */
interface VideoBrowsingTransitionPort {
    val canRunTransition: Boolean
    fun currentViewport(): VideoViewportMetrics
    fun openBrowsingChild(
        snapshot: VideoBrowsingState,
        useNativeReturn: Boolean,
        fromPlaybackEnd: Boolean,
        onFallback: () -> Unit,
    )
    fun launchReplacement(snapshot: VideoBrowsingState): Boolean
    fun pauseForInPlaceSwitch()
    fun pauseBeforeTransition()
    fun exitRootPage()
}

/**
 * 单个 Player Page 会话内的视频浏览栈与 Returning To Player 唯一真相源。
 * 统一托管访问历史、返回栈、保留父页链、重入锁与退出/返回转场仲裁；
 * 不依赖运行时 Intent extra，避免页面重建后残留标志误拦截后台交接与小窗。
 */
class VideoBrowsingSession(private val now: () -> Long = System::currentTimeMillis) {
    private val mutableState = MutableStateFlow(VideoBrowsingState())
    val state = mutableState.asStateFlow()

    private var retainedParent: RetainedVideoParentPort? = null
    private var retainedChildKey: String? = null
    private var opening: Boolean = false
    private var returning: Boolean = false

    val currentKey: String?
        get() = mutableState.value.current?.key

    val currentVideo: VideoItem?
        get() = mutableState.value.current?.video

    val hasRetainedParent: Boolean
        get() = retainedParent?.isAlive == true

    val isReturningToPlayer: Boolean
        get() {
            val current = mutableState.value
            return current.backStack.size > 1 || hasRetainedParent || current.rootOpenedFromPlayer
        }

    fun start(
        video: VideoItem,
        rootOpenedFromPlayer: Boolean = false,
        rootSeasonId: Long = 0L,
    ) {
        if (mutableState.value.current == null) {
            mutableState.value = VideoBrowsingState(
                rootOpenedFromPlayer = rootOpenedFromPlayer,
                rootSeasonId = rootSeasonId,
            )
            open(video)
        }
    }

    fun open(video: VideoItem, forceAutoPlay: Boolean = false): Boolean {
        mutableState.value = snapshotAfterOpen(video, forceAutoPlay) ?: return false
        return true
    }

    fun replacePortrait(video: VideoItem) {
        val current = mutableState.value
        val next = snapshotAfterOpen(video, forceAutoPlay = true) ?: return
        val visit = next.current ?: return
        mutableState.value = next.copy(
            backStack = current.backStack.dropLast(1) + visit.copy(returnAnchor = current.current?.returnAnchor),
            visits = next.visits.takeLast(100),
            rootOpenedFromPlayer = current.rootOpenedFromPlayer,
            rootSeasonId = current.rootSeasonId,
        )
    }

    internal fun snapshotAfterOpen(
        video: VideoItem,
        forceAutoPlay: Boolean = false,
        returnAnchor: VideoReturnAnchor? = null,
    ): VideoBrowsingState? {
        val current = mutableState.value
        if (video.bvid.isBlank() && video.aid <= 0L) return null
        val visit = VideoVisit(video, now(), forceAutoPlay, returnAnchor)
        if (visit.key == current.current?.key) return null
        return VideoBrowsingState(
            visits = current.visits.filterNot { it.key == visit.key } + visit,
            backStack = current.backStack.filterNot { it.key == visit.key } + visit,
            rootOpenedFromPlayer = current.rootOpenedFromPlayer,
            rootSeasonId = current.rootSeasonId,
        )
    }

    internal fun snapshotAfterBack(): VideoBrowsingState? {
        val current = mutableState.value
        if (current.backStack.size < 2) return null
        val previous = current.backStack.dropLast(1)
        val anchor = current.current?.returnAnchor?.takeIf { it.sourceKey == previous.last().key }
        return current.copy(backStack = previous, restoredAnchor = anchor)
    }

    fun restore(snapshot: VideoBrowsingState) {
        mutableState.value = snapshot
    }

    fun restoreFromHandoff(snapshot: VideoBrowsingState, parent: RetainedVideoParentPort?) {
        discardRetainedParents()
        mutableState.value = snapshot
        retainedParent = parent
        retainedChildKey = snapshot.current?.key
        opening = false
        returning = false
    }

    fun removeVisit(key: String): Boolean {
        val current = mutableState.value
        if (current.current?.key == key || current.visits.none { it.key == key }) return false
        val next = VideoBrowsingState(
            visits = current.visits.filterNot { it.key == key },
            backStack = current.backStack.filterNot { it.key == key },
            rootOpenedFromPlayer = current.rootOpenedFromPlayer,
            rootSeasonId = current.rootSeasonId,
        )
        mutableState.value = next
        val parent = retainedParent
        if (parent != null) {
            val previousKey = next.backStack.getOrNull(next.backStack.size - 2)?.key
            if (next.backStack.size <= 1 || previousKey != parent.currentKey) {
                discardRetainedParents()
            }
        }
        return true
    }

    internal fun goBack(): Boolean {
        mutableState.value = snapshotAfterBack() ?: return false
        return true
    }

    fun openRelatedWithTransition(
        video: VideoItem,
        anchor: VideoReturnAnchor?,
        fromPlaybackEnd: Boolean,
        port: VideoBrowsingTransitionPort,
    ) {
        if (opening || returning) return
        val next = snapshotAfterOpen(video, forceAutoPlay = fromPlaybackEnd, returnAnchor = anchor) ?: return
        if (!port.canRunTransition) {
            port.pauseForInPlaceSwitch()
            restore(next)
            return
        }
        opening = true
        port.pauseBeforeTransition()
        port.openBrowsingChild(next, useNativeReturn = true, fromPlaybackEnd = fromPlaybackEnd) {
            opening = false
            port.pauseForInPlaceSwitch()
            restore(next)
        }
    }

    fun selectFromStack(
        video: VideoItem,
        port: VideoBrowsingTransitionPort,
        onDismiss: () -> Unit,
    ) {
        if (opening || returning) return
        val next = snapshotAfterOpen(video, forceAutoPlay = true)
        if (next == null) {
            onDismiss()
            return
        }
        if (!port.canRunTransition) {
            onDismiss()
            port.pauseForInPlaceSwitch()
            restore(next)
            return
        }
        opening = true
        port.openBrowsingChild(next, useNativeReturn = false, fromPlaybackEnd = false) {
            opening = false
            onDismiss()
            port.pauseForInPlaceSwitch()
            restore(next)
        }
    }

    fun navigateBack(
        port: VideoBrowsingTransitionPort,
        log: (String, String) -> Unit = { _, _ -> },
    ) {
        val current = mutableState.value
        val next = snapshotAfterBack()
        log(
            "VIDEO_EXIT",
            "navigation.onBack bvid=${current.current?.video?.bvid} nextIsNull=${next == null} " +
                "returning=$returning backStackSize=${current.backStack.size} " +
                "returningToPlayer=$isReturningToPlayer hasRetainedParent=$hasRetainedParent",
        )
        if (returning) return
        if (next == null) {
            discardRetainedParents()
            port.exitRootPage()
            return
        }
        returning = true
        if (!port.canRunTransition) {
            port.pauseForInPlaceSwitch()
            restore(next)
            returning = false
            return
        }
        val anchor = next.restoredAnchor?.takeIf { it.matchesViewport(port.currentViewport()) }
        if (anchor != null && tryReturnToRetainedParent(next)) {
            log("VIDEO_EXIT", "navigateBack->returnToRetainedParent")
            return
        }
        if (port.launchReplacement(next.copy(restoredAnchor = anchor))) {
            log("VIDEO_EXIT", "navigateBack->launchReplacement")
            return
        }
        port.pauseForInPlaceSwitch()
        restore(next)
        returning = false
    }

    fun onHostResumed() {
        opening = false
        returning = false
    }

    fun onHostDestroyed(isFinishing: Boolean) {
        if (isFinishing) discardRetainedParents()
    }

    fun detachRetainedParent(): RetainedVideoParentPort? {
        val parent = retainedParent
        retainedParent = null
        retainedChildKey = null
        return parent
    }

    fun discardRetainedParents() {
        detachRetainedParent()?.discardSilently()
    }

    fun clear() {
        discardRetainedParents()
        opening = false
        returning = false
        mutableState.value = VideoBrowsingState()
    }

    private fun tryReturnToRetainedParent(snapshot: VideoBrowsingState): Boolean {
        val parent = retainedParent ?: return false
        if (!parent.isAlive) return false
        if (retainedChildKey != mutableState.value.current?.key ||
            parent.currentKey != snapshot.current?.key
        ) {
            return false
        }
        retainedParent = null
        retainedChildKey = null
        return parent.restoreAndReveal(snapshot)
    }
}
