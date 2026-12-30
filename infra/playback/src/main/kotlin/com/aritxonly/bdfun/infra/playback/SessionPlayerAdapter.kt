@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.graphics.Bitmap
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import com.aritxonly.bdfun.core.application.BackgroundPlaybackPort
import com.aritxonly.bdfun.core.application.MediaQueueEntry
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.aritxonly.bdfun.core.domain.computeAudioQuickSeekTarget
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

internal interface SessionTransportHandler {
    fun onPlay()
    fun onPause()
    fun onToggle() = Unit
    fun onSeekTo(positionMs: Long)
    fun onSeekBy(deltaMs: Long)
    fun onSkipToNext()
    fun onSkipToPrevious()
    fun onSelectQueueItem(index: Int)
    fun onStop()
}

/**
 * 前后台统一的媒体控制分发适配器：
 * 1. 播完（Ended 且 playWhenReady=true）后收到播放指令能触发重播，收到暂停指令不会误触重播；
 * 2. 快捷快进/快退只读取一次快照并统一走 [computeAudioQuickSeekTarget]。
 */
internal class PlaybackTransportAdapter(
    private val snapshot: () -> PlaybackSnapshot,
    private val play: () -> Unit,
    private val pause: () -> Unit,
    private val seekTo: (Long) -> Unit,
    private val skipNext: () -> Unit,
    private val skipPrevious: () -> Unit,
    private val selectQueue: (Int) -> Unit,
    private val stop: () -> Unit,
) : SessionTransportHandler {
    override fun onPlay() {
        val tick = snapshot()
        if (tick.error != null || !playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) {
            play()
        }
    }

    override fun onPause() {
        val tick = snapshot()
        if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) {
            pause()
        }
    }

    override fun onToggle() {
        val tick = snapshot()
        if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) pause() else play()
    }

    override fun onSeekTo(positionMs: Long) {
        seekTo(positionMs.coerceAtLeast(0L))
    }

    override fun onSeekBy(deltaMs: Long) {
        val tick = snapshot()
        seekTo(computeAudioQuickSeekTarget(tick.positionMs, tick.durationMs, deltaMs))
    }

    override fun onSkipToNext() = skipNext()
    override fun onSkipToPrevious() = skipPrevious()
    override fun onSelectQueueItem(index: Int) = selectQueue(index)
    override fun onStop() = stop()
}

internal fun createForegroundTransportHandler(
    playback: PlaybackController,
    skipNext: () -> Unit,
    skipPrevious: () -> Unit,
    selectQueue: (Int) -> Unit,
): SessionTransportHandler = PlaybackTransportAdapter(
    snapshot = playback::refresh,
    play = playback::play,
    pause = playback::pause,
    seekTo = playback::seekTo,
    skipNext = skipNext,
    skipPrevious = skipPrevious,
    selectQueue = selectQueue,
    stop = playback::pause,
)

internal fun createBackgroundTransportHandler(
    playback: BackgroundPlaybackPort,
): SessionTransportHandler = PlaybackTransportAdapter(
    snapshot = { playback.playbackSnapshot },
    play = playback::togglePlayPause,
    pause = playback::togglePlayPause,
    seekTo = playback::seekTo,
    skipNext = playback::next,
    skipPrevious = playback::previous,
    selectQueue = playback::selectQueueItem,
    stop = playback::exit,
)

internal data class SessionMediaMetadata(
    val title: String = "正在播放",
    val artist: String = "bdFun Neo",
    val shareUrl: String = "",
    val artwork: Bitmap? = null,
    val artworkData: ByteArray? = null,
    val durationMs: Long = 0L,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SessionMediaMetadata) return false
        return title == other.title &&
            artist == other.artist &&
            shareUrl == other.shareUrl &&
            artwork == other.artwork &&
            artworkData.contentEquals(other.artworkData) &&
            durationMs == other.durationMs
    }

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + artist.hashCode()
        result = 31 * result + shareUrl.hashCode()
        result = 31 * result + (artwork?.hashCode() ?: 0)
        result = 31 * result + (artworkData?.contentHashCode() ?: 0)
        result = 31 * result + durationMs.hashCode()
        return result
    }
}

/**
 * 统一 Media3 [SimpleBasePlayer] 适配器：前后台移交只切换 [SessionTransportHandler]，
 * 底层 [androidx.media3.session.MediaSession] 与平台 Token 保持同一个实例不重建。
 */
internal class SessionPlayerAdapter(looper: Looper) : SimpleBasePlayer(looper) {
    private var transport: SessionTransportHandler? = null
    private var media = SessionMediaMetadata()
    private var queue: List<MediaQueueEntry> = emptyList()
    private var queueIndex: Int = 0
    private var playbackStateProjection = Media3SessionPlaybackState(
        playbackState = Player.STATE_IDLE,
        playWhenReady = false,
        isPlaying = false,
    )
    private var positionMs: Long = 0L
    private var speed: Float = 1f

    fun setTransportHandler(handler: SessionTransportHandler?) {
        transport = handler
    }

    fun triggerCustomSeek(deltaMs: Long) {
        transport?.onSeekBy(deltaMs)
    }

    fun currentMetadataSnapshot(): SessionMediaMetadata = media

    fun updateMediaMetadata(metadata: SessionMediaMetadata) {
        if (media == metadata) return
        media = metadata
        invalidateState()
    }

    fun updateQueue(entries: List<MediaQueueEntry>, currentIndex: Int) {
        val normalizedIndex = if (entries.isEmpty()) 0 else currentIndex.coerceIn(0, entries.lastIndex)
        if (queue == entries && queueIndex == normalizedIndex) return
        queue = entries
        queueIndex = normalizedIndex
        invalidateState()
    }

    fun updatePlayback(snapshot: PlaybackSnapshot) {
        val nextProjection = mediaSessionPlaybackState(snapshot)
        val nextPos = snapshot.positionMs.coerceAtLeast(0L)
        val nextSpeed = snapshot.speed.coerceAtLeast(0.1f)
        val nextDuration = if (snapshot.durationMs > 0L) snapshot.durationMs else media.durationMs
        if (playbackStateProjection == nextProjection &&
            positionMs == nextPos &&
            speed == nextSpeed &&
            media.durationMs == nextDuration
        ) {
            return
        }
        playbackStateProjection = nextProjection
        positionMs = nextPos
        speed = nextSpeed
        if (nextDuration != media.durationMs) {
            media = media.copy(durationMs = nextDuration)
        }
        invalidateState()
    }

    fun clearSession() {
        transport = null
        queue = emptyList()
        queueIndex = 0
        media = SessionMediaMetadata()
        playbackStateProjection = Media3SessionPlaybackState(Player.STATE_IDLE, false, false)
        positionMs = 0L
        speed = 1f
        invalidateState()
    }

    override fun getState(): State {
        val durationUs = if (media.durationMs > 0L) media.durationMs * 1_000L else C.TIME_UNSET
        val activeMetadata = MediaMetadata.Builder()
            .setTitle(media.title)
            .setArtist(media.artist)
            .apply {
                if (media.durationMs > 0L) setDurationMs(media.durationMs)
                media.artworkData?.takeIf { it.isNotEmpty() }?.let {
                    setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
            .build()
        val playlist = if (queue.isNotEmpty()) {
            queue.mapIndexed { index, entry ->
                val itemMeta = if (index == queueIndex) {
                    activeMetadata
                } else {
                    MediaMetadata.Builder()
                        .setTitle(entry.title)
                        .setArtist(entry.subtitle)
                        .build()
                }
                MediaItemData.Builder(entry.mediaId)
                    .setMediaItem(MediaItem.Builder().setMediaId(entry.mediaId).setMediaMetadata(itemMeta).build())
                    .setMediaMetadata(itemMeta)
                    .setIsSeekable(index != queueIndex || media.durationMs > 0L)
                    .setDurationUs(if (index == queueIndex) durationUs else C.TIME_UNSET)
                    .build()
            }
        } else {
            listOf(
                MediaItemData.Builder("current")
                    .setMediaItem(MediaItem.Builder().setMediaId("current").setMediaMetadata(activeMetadata).build())
                    .setMediaMetadata(activeMetadata)
                    .setIsSeekable(media.durationMs > 0L)
                    .setDurationUs(durationUs)
                    .build(),
            )
        }
        val commands = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_PREPARE,
                Player.COMMAND_STOP,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_GET_METADATA,
                Player.COMMAND_SET_SPEED_AND_PITCH,
                Player.COMMAND_GET_AUDIO_ATTRIBUTES,
            )
            .build()
        val error = playbackStateProjection.errorCode?.let {
            PlaybackException(it, null, PlaybackException.ERROR_CODE_UNSPECIFIED)
        }
        return State.Builder()
            .setAvailableCommands(commands)
            .setPlaybackState(playbackStateProjection.playbackState)
            .setPlayWhenReady(playbackStateProjection.playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlayerError(error)
            .setContentPositionMs(positionMs)
            .setPlaybackParameters(PlaybackParameters(speed))
            .setSeekBackIncrementMs(AUDIO_QUICK_SEEK_STEP_MS)
            .setSeekForwardIncrementMs(AUDIO_QUICK_SEEK_STEP_MS)
            .setPlaylist(playlist)
            .setRepeatMode(if (playlist.size > 1) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF)
            .setCurrentMediaItemIndex(if (queue.isNotEmpty()) queueIndex.coerceIn(0, playlist.lastIndex) else 0)
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) transport?.onPlay() else transport?.onPause()
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleStop(): ListenableFuture<*> {
        transport?.onStop()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> transport?.onSkipToNext()
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> transport?.onSkipToPrevious()
            Player.COMMAND_SEEK_TO_MEDIA_ITEM -> transport?.onSelectQueueItem(mediaItemIndex)
            Player.COMMAND_SEEK_BACK -> transport?.onSeekBy(-AUDIO_QUICK_SEEK_STEP_MS)
            Player.COMMAND_SEEK_FORWARD -> transport?.onSeekBy(AUDIO_QUICK_SEEK_STEP_MS)
            Player.COMMAND_SEEK_TO_DEFAULT_POSITION -> {
                if (playbackStateProjection.playbackState == Player.STATE_ENDED) {
                    transport?.onPlay()
                } else {
                    transport?.onSeekTo(0L)
                }
            }
            else -> transport?.onSeekTo(positionMs.coerceAtLeast(0L))
        }
        return Futures.immediateVoidFuture()
    }
}
