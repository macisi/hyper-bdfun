@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackFailure
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.domain.LivePlayback
import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 直播播放器。
 *
 * 拉流请求必须自带和网页一致的 Referer / UA / Cookie：B 站直播 CDN 会按 Referer 校验，
 * ExoPlayer 默认的 `ExoPlayerLib/…` UA 也会被部分节点拒绝，表现就是有地址但一直黑屏。
 *
 * 另外挂一个平台 MediaSession，把播放/暂停暴露给系统媒体控件（锁屏、蓝牙耳机、
 * 通知栏媒体面板）。直播没有进度可拖，所以只上报播放/暂停/停止三种动作。
 */
class Media3LivePlayback(
    context: Context,
    private val layoutId: Int,
    cookie: String = "",
) : LivePlayback {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val httpDataSource = HyperHttpEngineFactory.createFactory(
        context = appContext,
        userAgent = LIVE_UA,
        headers = buildMap {
            put("Referer", "https://live.bilibili.com/")
            put("Origin", "https://live.bilibili.com")
            if (cookie.isNotBlank()) put("Cookie", cookie)
        },
        connectTimeoutMs = 15_000,
        readTimeoutMs = 15_000,
        allowCrossProtocolRedirects = true,
    )

    private val trackSelector = DefaultTrackSelector(appContext)
    private val spatialState = probeSpatializerCapabilities(appContext)
    private var backgroundAudioOnly = false

    private val player = ExoPlayer.Builder(appContext)
        .setTrackSelector(trackSelector)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(appContext, httpDataSource),
            ),
        )
        .build()
        .apply { playWhenReady = true }

    private var controlsEnabled = false
    private var commandListener: ((Boolean) -> Unit)? = null
    private var released = false
    private val videoRatio = MutableStateFlow(0f)
    val aspectRatio: StateFlow<Float> = videoRatio
    private val snapshotState = MutableStateFlow(PlaybackSnapshot())
    private val listeners = CopyOnWriteArraySet<PlaybackController.Listener>()
    private val controllerAdapter by lazy { LivePlaybackControllerAdapter() }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val prev = snapshotState.value
            val next = refreshSnapshot()
            if (prev.phase != next.phase) listeners.forEach { it.onPhaseChanged(next.phase) }
            publishState()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            refreshSnapshot()
            publishState()
            notifyCommand(playWhenReady)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val prev = snapshotState.value
            val next = refreshSnapshot()
            if (prev.playing != next.playing) listeners.forEach { it.onPlayingChanged(next.playing) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val failure = PlaybackFailure(error.errorCodeName, error.message)
            snapshotState.value = buildSnapshot(failure)
            listeners.forEach { it.onError(failure) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            syncAudioPolicy()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            if (ratio.isFinite() && ratio > 0f) videoRatio.value = ratio
        }
    }

    init {
        player.addListener(playerListener)
    }

    private val mediaSession = MediaSession(appContext, "bdFunLive").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                player.play()
                publishState()
                notifyCommand(true)
            }

            override fun onPause() {
                player.pause()
                publishState()
                notifyCommand(false)
            }

            override fun onStop() {
                player.pause()
                publishState()
                notifyCommand(false)
            }
        })
    }

    override fun prepare(url: String) {
        onPlayerThread {
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.play()
            publishState()
        }
    }

    override fun play() = onPlayerThread {
        player.play()
        publishState()
    }

    override fun pause() = onPlayerThread {
        player.pause()
        publishState()
    }

    override fun release() {
        // 后台交接回收会从 bdFun-player-teardown 线程调用；Media3 的 Player 只能在应用主线程访问，
        // 否则 removeListener/release 会抛异常并被吞掉，旧播放器和解码线程永远不释放。
        if (Looper.myLooper() != player.applicationLooper) {
            mainHandler.post { release() }
            return
        }
        if (released) return
        released = true
        player.removeListener(playerListener)
        listeners.clear()
        mediaSession.isActive = false
        mediaSession.release()
        commandListener = null
        player.release()
        snapshotState.value = PlaybackSnapshot()
    }

    private fun onPlayerThread(block: () -> Unit) {
        if (Looper.myLooper() == player.applicationLooper) block() else mainHandler.post(block)
    }

    override fun setVideoEnabled(enabled: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, !enabled)
            .build()
    }

    fun asPlaybackController(): PlaybackController = controllerAdapter

    private fun applyBackgroundAudioOnly(enabled: Boolean) {
        backgroundAudioOnly = enabled
        syncAudioPolicy()
    }

    private fun syncAudioPolicy() {
        syncHyperAudioPolicy(
            trackSelector = trackSelector,
            spatialState = spatialState,
            audioFormat = player.audioFormat,
            tracks = player.currentTracks,
            audioOnlyBackground = backgroundAudioOnly,
            speed = 1f,
            loudnessEq = false,
        )
    }

    private fun refreshSnapshot(): PlaybackSnapshot =
        buildSnapshot(snapshotState.value.error).also { snapshotState.value = it }

    private fun buildSnapshot(error: PlaybackFailure?): PlaybackSnapshot {
        val state = player.playbackState
        val phase = when (state) {
            Player.STATE_BUFFERING -> PlaybackPhase.Buffering
            Player.STATE_READY -> PlaybackPhase.Ready
            Player.STATE_ENDED -> PlaybackPhase.Ended
            else -> PlaybackPhase.Idle
        }
        return PlaybackSnapshot(
            playing = player.isPlaying,
            playWhenReady = player.playWhenReady,
            phase = phase,
            ready = state == Player.STATE_READY,
            ended = state == Player.STATE_ENDED,
            positionMs = 0L,
            bufferedMs = 0L,
            durationMs = 0L,
            speed = 1f,
            error = error,
        )
    }

    private inner class LivePlaybackControllerAdapter : PlaybackController {
        override val state: StateFlow<PlaybackSnapshot> = snapshotState.asStateFlow()
        override fun refresh(): PlaybackSnapshot = refreshSnapshot()
        override fun currentPositionMs(): Long = 0L
        override fun prepare(source: PlaybackSource) = this@Media3LivePlayback.prepare(source.videoUrl)
        override fun play() = this@Media3LivePlayback.play()
        override fun pause() = this@Media3LivePlayback.pause()
        override fun seekTo(positionMs: Long) {}
        override fun setSpeed(speed: Float) {}
        override fun setBackgroundAudioOnly(enabled: Boolean) = applyBackgroundAudioOnly(enabled)
        override fun acknowledgeEnd() {}
        override fun release() = this@Media3LivePlayback.release()
        override fun addListener(listener: PlaybackController.Listener) { listeners.add(listener) }
        override fun removeListener(listener: PlaybackController.Listener) { listeners.remove(listener) }
    }

    override fun updateMediaMetadata(title: String, artist: String, artworkUrl: String?) {
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .apply {
                if (!artworkUrl.isNullOrBlank()) {
                    putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, artworkUrl)
                    putString(MediaMetadata.METADATA_KEY_ART_URI, artworkUrl)
                }
            }
            .build()
        mediaSession.setMetadata(metadata)
    }

    override fun setMediaControlsEnabled(enabled: Boolean) {
        controlsEnabled = enabled
        mediaSession.isActive = enabled
        if (enabled) publishState()
    }

    override fun setPlaybackCommandListener(listener: ((Boolean) -> Unit)?) {
        commandListener = listener
    }

    /** 直播没有进度，position 只上报 0；playing 决定图标是播放还是暂停。 */
    private fun publishState() {
        if (!controlsEnabled) return
        val playing = player.playWhenReady
        val state = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP,
                )
                .setState(state, 0L, if (playing) 1f else 0f)
                .build(),
        )
    }

    /** 媒体键回调在 binder 线程，改 UI 状态必须切回主线程。 */
    private fun notifyCommand(playing: Boolean) {
        val listener = commandListener ?: return
        mainHandler.post { listener(playing) }
    }

    fun createView(context: Context): View = (LayoutInflater.from(context).inflate(layoutId, null) as PlayerView).apply {
        useController = false
        setShutterBackgroundColor(android.graphics.Color.BLACK)
        this.player = this@Media3LivePlayback.player
    }

    fun bindView(view: View) { (view as PlayerView).player = player }
    fun releaseView(view: View) { (view as PlayerView).player = null }

    private companion object {
        const val LIVE_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
    }
}
