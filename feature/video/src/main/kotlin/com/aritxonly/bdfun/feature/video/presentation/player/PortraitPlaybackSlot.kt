package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.round
import androidx.compose.ui.viewinterop.AndroidView
import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackSourceRefresher
import com.aritxonly.bdfun.core.application.ReclaimedPlayback
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

val LocalPortraitSlot = staticCompositionLocalOf<PortraitPlaybackSlot?> { null }

/** 竖屏切到 PinnedOutput 图层输出时返回 true；此时上层不可画不透明黑底，以免遮住底层 SurfaceView。 */
@Composable
fun isUsingPinnedPortraitOutput(pictureInPicture: Boolean): Boolean {
    val slot = LocalPortraitSlot.current
    return slot != null && LocalPortraitMode.current?.active == true &&
        !slot.directAllowed && !pictureInPicture
}

/** 每个分页独占播放器和原生输出。只有当前页挂载媒体会话、进度上报和手势。 */
class PortraitPlaybackSlot(
    directAllowed: Boolean = true,
    reclaimed: ReclaimedPlayback? = null,
    private val preferTextureOutput: Boolean = false,
    private val releasePlayer: (VideoPlaybackPlatform) -> Unit = { it.release() },
    private val onTransfer: (VideoPlaybackPlatform) -> Unit = {},
    private val acquirePlayer: (onEvict: () -> Unit) -> VideoPlaybackPlatform,
) {
    internal val handedOffState: HandedOffPlaybackState? = reclaimed?.state
    private val reclaimedController = reclaimed?.controller as? VideoPlaybackPlatform
    private var reclaimedMediaKey: String? = reclaimed?.state?.mediaKey
    private var boundPlayer: VideoPlaybackPlatform? = reclaimedController
    private var listenerAttached = false
    internal val player: VideoPlaybackPlatform
        get() = boundPlayer ?: acquirePlayer(::onEvicted).also { boundPlayer = it }
    private var source: PlaybackSource? = null
    private var handedOff = false
    private var attached = false
    private var disposed = false
    var frame by mutableStateOf(reclaimed?.state?.mediaKey)
        private set
    /**
     * 从详情页点「竖屏」进入时，当前页先继续用原来的直连输出，避免换输出表面时黑一帧；
     * 页面被滑走、不再显示当前画面后，再切到 PinnedOutput 的图层输出。
     */
    var directAllowed by mutableStateOf(directAllowed)
    private val listener = object : PlaybackController.Listener {
        override fun onRenderedFirstFrame() { frame = source?.mediaKey }
    }

    private var output by mutableStateOf<com.aritxonly.bdfun.feature.video.presentation.VideoOutput?>(null)
    private var rootCoords: LayoutCoordinates? = null
    private var targetCoords: LayoutCoordinates? = null
    private var pinnedBounds by mutableStateOf<IntRect?>(null)

    private fun updatePinnedBounds() {
        val root = rootCoords
        val target = targetCoords
        pinnedBounds = if (root != null && target != null && root.isAttached && target.isAttached &&
            target.size.width > 0 && target.size.height > 0) {
            IntRect(root.localPositionOf(target).round(), target.size)
        } else {
            null
        }
    }

    private fun onEvicted() {
        val current = boundPlayer ?: return
        if (listenerAttached) {
            current.removeListener(listener)
            listenerAttached = false
        }
        boundPlayer = null
        source = null
        frame = null
    }

    // 零拷贝 SurfaceView 固定在本页同一个位置，由 DrawOutput 回传实际矩形驱动偏移与尺寸。
    @Composable
    fun PinnedOutput() {
        val density = LocalDensity.current
        DisposableEffect(this) {
            onDispose {
                rootCoords = null
                pinnedBounds = null
            }
        }
        Box(
            Modifier.fillMaxSize().onGloballyPositioned { coords ->
                rootCoords = coords
                updatePinnedBounds()
            },
        ) {
            val bounds = pinnedBounds
            val placement = if (bounds != null && bounds.width > 0 && bounds.height > 0) {
                Modifier
                    .offset { IntOffset(bounds.left, bounds.top) }
                    .size(with(density) { bounds.width.toDp() }, with(density) { bounds.height.toDp() })
            } else {
                Modifier.fillMaxSize()
            }
            AndroidView(
                factory = { PlayerOutputHost(it) },
                modifier = placement,
                update = { host ->
                    val current = player
                    host.bind(current) {
                        if (preferTextureOutput) current.createPortraitOutput(host.context)
                        else current.createOutput(host.context)
                    }
                    output = host.currentOutput
                },
                onRelease = { host ->
                    if (output === host.currentOutput) output = null
                    host.dispose()
                },
            )
        }
    }

    /** 当前页仅测量并上报目标矩形给 PinnedOutput 直接排布真实 SurfaceView，避免录制黑底。 */
    @Composable
    internal fun DrawOutput(ui: VideoPlayerUiStateHolder) {
        val view = output
        val mirror = ui.fsMirror.value
        SideEffect {
            ui.playerViewRef.value = view
            view?.mirrored = mirror
        }
        DisposableEffect(this) {
            onDispose {
                targetCoords = null
                pinnedBounds = null
            }
        }
        Box(
            Modifier.fillMaxSize().onGloballyPositioned { coords ->
                targetCoords = coords
                updatePinnedBounds()
            },
        )
    }

    fun prepare(next: PlaybackSource, refresher: PlaybackSourceRefresher? = null) {
        if (disposed) return
        val current = player
        val previous = source
        if (!listenerAttached) {
            current.addListener(listener)
            listenerAttached = true
        }
        if (previous != null && previous.mediaKey == next.mediaKey && previous.videoUrl == next.videoUrl &&
            previous.audioUrl == next.audioUrl && previous.videoTarget == next.videoTarget &&
            current.refresh().error == null) {
            if (refresher != null) current.updateSourceRefresher(refresher)
            current.setSpeed(next.speed)
            if (next.autoPlay) current.play()
            return
        }
        val previousBvid = (previous?.mediaKey ?: reclaimedMediaKey)?.substringBefore(":")
        val nextBvid = next.mediaKey?.substringBefore(":")
        // 仅在真正切换到不同视频时清空首帧标记；同视频切画质/音轨/刷新 URL 保持上一帧，防止闪回黑屏。
        if (previousBvid == null || nextBvid == null || previousBvid != nextBvid) {
            frame = null
        }
        source = next
        reclaimedMediaKey = null
        current.prepare(next, refresher)
    }

    fun activate(bvid: String) {
        if ((source?.mediaKey ?: reclaimedMediaKey)?.substringBefore(":") == bvid && !disposed && !handedOff) player.play()
    }

    fun pause() {
        val current = boundPlayer ?: return
        if (!disposed && !handedOff) current.pause()
    }

    internal fun attach() { attached = true }

    internal fun detach(transfer: Boolean) {
        attached = false
        handedOff = transfer
        val current = boundPlayer ?: return
        if (transfer) {
            if (listenerAttached) {
                current.removeListener(listener)
                listenerAttached = false
            }
            onTransfer(current)
            boundPlayer = null
        } else if (disposed) {
            if (listenerAttached) {
                current.removeListener(listener)
                listenerAttached = false
            }
            boundPlayer = null
            releasePlayer(current)
        } else {
            current.pause()
        }
    }

    fun dispose() {
        disposed = true
        val current = boundPlayer
        if (current != null && !attached && !handedOff) {
            if (listenerAttached) {
                current.removeListener(listener)
                listenerAttached = false
            }
            boundPlayer = null
            releasePlayer(current)
        }
    }
}
