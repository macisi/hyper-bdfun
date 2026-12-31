@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.playback

import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import android.graphics.Color
import android.graphics.Typeface
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.domain.LOCAL_VIDEO_BOOST_SPEED
import com.aritxonly.bdfun.core.domain.LocalVideoResizeMode
import com.aritxonly.bdfun.core.domain.clampLocalSeekMs
import com.aritxonly.bdfun.core.domain.localVideoProgressKey
import com.aritxonly.bdfun.core.domain.resolveLocalVideoTitle
import com.aritxonly.bdfun.core.domain.resolveSubtitleMimeType
import com.aritxonly.bdfun.core.domain.shouldRestoreLocalProgress
import com.aritxonly.bdfun.feature.localvideo.application.LocalVideoProgressStorage
import java.lang.ref.WeakReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class LocalVideoPlayerController(
    context: Context,
    private val progressStore: LocalVideoProgressStorage = LocalVideoProgressStore(context.applicationContext),
) {
    private val appContext = context.applicationContext
    private val mutableState = MutableStateFlow(LocalVideoPlaybackState())
    val state = mutableState.asStateFlow()

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext)
        .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
        .setHandleAudioBecomingNoisy(true)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            true,
        ).build()

    private val frameRateAdapter = com.aritxonly.bdfun.ui.AndroidSurfaceViewFrameRateAdapter()
    val surfaceFrameRatePort: com.aritxonly.bdfun.core.application.VideoSurfaceFrameRatePort = frameRateAdapter
    private var playerViewRef: WeakReference<PlayerView>? = null
    private var currentUri: Uri? = null
    private var progressKey: String = ""
    private var pendingResumeCheckMs: Long = 0L
    private var userSpeed: Float = 1.0f
    private var boostActive: Boolean = false

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = syncPlaybackSnapshot()

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                validatePendingResume()
                mutableState.update { it.copy(error = null) }
            }
            syncPlaybackSnapshot()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                mutableState.update { it.copy(media = it.media.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)) }
            }
        }

        override fun onTracksChanged(tracks: Tracks) = collectTracks(tracks)

        override fun onPlayerError(error: PlaybackException) {
            mutableState.update {
                it.copy(
                    playing = false, buffering = false,
                    error = error.localizedMessage?.takeIf { msg -> msg.isNotBlank() } ?: "无法播放该视频文件",
                )
            }
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            val detected = resolveLocalOutputMode(format)
            mutableState.update { state ->
                val nextMode = mergeLocalOutputMode(state.media.outputMode, detected)
                val nextFps = if (format.frameRate > 0f) format.frameRate else state.media.videoFrameRate
                if (nextMode == state.media.outputMode && nextFps == state.media.videoFrameRate) state
                else state.copy(media = state.media.copy(outputMode = nextMode, videoFrameRate = nextFps))
            }
        }
    }

    init {
        exoPlayer.addListener(listener)
        exoPlayer.addAnalyticsListener(analyticsListener)
    }

    fun currentMediaUri(): Uri? = currentUri

    fun createPlayerView(context: Context): View {
        val view = LayoutInflater.from(context).inflate(R.layout.teak_player_view_surface, null, false) as PlayerView
        view.player = exoPlayer
        view.resizeMode = aspectMode(mutableState.value.resizeMode)
        configureLocalSubtitleView(view)
        playerViewRef = WeakReference(view)
        frameRateAdapter.attach(view.videoSurfaceView as? android.view.SurfaceView)
        return view
    }

    fun syncPlayerView(view: View, hideSubtitles: Boolean = false) {
        val playerView = view as? PlayerView ?: return
        if (playerView.player !== exoPlayer) playerView.player = exoPlayer
        val desiredResize = aspectMode(mutableState.value.resizeMode)
        if (playerView.resizeMode != desiredResize) playerView.resizeMode = desiredResize
        configureLocalSubtitleView(playerView, hideSubtitles)
        playerViewRef = WeakReference(playerView)
        frameRateAdapter.attach(playerView.videoSurfaceView as? android.view.SurfaceView)
    }

    private fun configureLocalSubtitleView(playerView: PlayerView, hideSubtitles: Boolean = false) {
        val subtitleView = playerView.subtitleView ?: return
        subtitleView.visibility = if (hideSubtitles) View.GONE else View.VISIBLE
        subtitleView.setApplyEmbeddedStyles(false)
        subtitleView.setApplyEmbeddedFontSizes(false)
        subtitleView.setBottomPaddingFraction(0.10f)
        subtitleView.setStyle(
            CaptionStyleCompat(
                Color.WHITE,
                Color.argb(158, 0, 0, 0),
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_NONE,
                Color.TRANSPARENT,
                Typeface.DEFAULT,
            ),
        )
        // 外层 AndroidView 镜像翻转时反向抵消字幕视图，避免本地字幕左右反字。
        subtitleView.scaleX = if (mutableState.value.mirrored) -1f else 1f
    }

    fun load(uri: Uri, displayName: String?, sizeBytes: Long = -1L) {
        persistProgress()
        currentUri = uri
        val title = resolveLocalVideoTitle(displayName, uri.toString())
        progressKey = localVideoProgressKey(displayName, sizeBytes, uri.toString())
        val savedMs = progressStore.read(progressKey)
        val restore = savedMs >= 5_000L
        pendingResumeCheckMs = if (restore) savedMs else 0L
        mutableState.update {
            LocalVideoPlaybackState(
                media = LocalVideoMediaInfo(hasMedia = true, mediaKey = "$uri|${System.nanoTime()}", title = title),
                options = LocalVideoDisplayOptions(
                    speed = userSpeed, resizeMode = it.resizeMode,
                    loopSingle = it.loopSingle, mirrored = it.mirrored,
                    resumedFromMs = savedMs.takeIf { restore },
                ),
                buffering = true,
            )
        }
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        if (restore) exoPlayer.setMediaItem(MediaItem.fromUri(uri), savedMs)
        else exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.setPlaybackSpeed(effectiveSpeed())
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun attachExternalSubtitle(uri: Uri, displayName: String?) {
        val videoUri = currentUri ?: return
        val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = exoPlayer.playWhenReady
        val label = resolveLocalVideoTitle(displayName, uri.toString())
        val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(resolveSubtitleMimeType(displayName ?: uri.toString()))
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).setLabel(label).build()
        val mediaItem = MediaItem.Builder().setUri(videoUri).setSubtitleConfigurations(listOf(subtitleConfig)).build()
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        mutableState.update { it.copy(tracks = it.tracks.copy(externalSubtitleName = label, subtitlesDisabled = false), error = null) }
        exoPlayer.setMediaItem(mediaItem, positionMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying
    }

    fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        val group = exoPlayer.currentTracks.groups.getOrNull(groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, trackIndex)).build()
    }

    fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int) {
        val group = exoPlayer.currentTracks.groups.getOrNull(groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, trackIndex)).build()
        mutableState.update { it.copy(tracks = it.tracks.copy(subtitlesDisabled = false)) }
    }

    fun disableSubtitles() {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).clearOverridesOfType(C.TRACK_TYPE_TEXT).build()
        mutableState.update { it.copy(tracks = it.tracks.copy(subtitlesDisabled = true)) }
    }

    fun togglePlayPause() {
        if (exoPlayer.playbackState == Player.STATE_ENDED) { exoPlayer.seekTo(0L); exoPlayer.play() }
        else if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
        syncPlaybackSnapshot()
    }

    fun pause() { exoPlayer.pause(); syncPlaybackSnapshot() }
    fun play() { exoPlayer.play(); syncPlaybackSnapshot() }
    fun dismissResumeBanner() { mutableState.update { it.copy(options = it.options.copy(resumedFromMs = null)) } }
    fun restartFromBeginning() { seekTo(0L); dismissResumeBanner(); progressStore.clear(progressKey) }

    fun seekTo(targetMs: Long) {
        val clamped = clampLocalSeekMs(targetMs, exoPlayer.duration.coerceAtLeast(0L))
        exoPlayer.seekTo(clamped)
        mutableState.update { it.copy(positionMs = clamped, ended = false) }
    }

    fun setSpeed(speed: Float) {
        userSpeed = speed
        exoPlayer.setPlaybackSpeed(effectiveSpeed())
        mutableState.update { it.copy(options = it.options.copy(speed = speed)) }
    }

    fun setBoost(active: Boolean) {
        if (boostActive == active) return
        boostActive = active
        exoPlayer.setPlaybackSpeed(effectiveSpeed())
        mutableState.update { it.copy(options = it.options.copy(boostActive = active)) }
    }

    fun setResizeMode(mode: LocalVideoResizeMode) {
        playerViewRef?.get()?.resizeMode = aspectMode(mode)
        mutableState.update { it.copy(options = it.options.copy(resizeMode = mode)) }
    }

    fun cycleResizeMode() = setResizeMode(mutableState.value.resizeMode.next())

    fun toggleLoop() {
        val next = !mutableState.value.loopSingle
        exoPlayer.repeatMode = if (next) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        mutableState.update { it.copy(options = it.options.copy(loopSingle = next)) }
    }

    fun toggleMirror() = mutableState.update { it.copy(options = it.options.copy(mirrored = !it.mirrored)) }

    fun retry() {
        val uri = currentUri ?: return
        mutableState.update { it.copy(error = null, buffering = true) }
        if (exoPlayer.mediaItemCount == 0) exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun refreshPosition() {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val current = mutableState.value
        if (current.positionMs != pos || current.durationMs != dur) {
            mutableState.update { it.copy(positionMs = pos, durationMs = dur) }
        }
    }

    fun persistProgress() {
        if (progressKey.isBlank() || currentUri == null) return
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        progressStore.save(progressKey, pos, dur)
    }

    fun release() {
        persistProgress()
        frameRateAdapter.detach()
        playerViewRef?.get()?.player = null
        playerViewRef = null
        exoPlayer.removeListener(listener)
        exoPlayer.removeAnalyticsListener(analyticsListener)
        exoPlayer.release()
    }

    private fun validatePendingResume() {
        val saved = pendingResumeCheckMs
        if (saved <= 0L) return
        pendingResumeCheckMs = 0L
        val duration = exoPlayer.duration.coerceAtLeast(0L)
        if (!shouldRestoreLocalProgress(saved, duration)) {
            progressStore.clear(progressKey)
            exoPlayer.seekTo(0L)
            mutableState.update { it.copy(options = it.options.copy(resumedFromMs = null), positionMs = 0L) }
        }
    }

    private fun effectiveSpeed(): Float =
        if (boostActive) maxOf(LOCAL_VIDEO_BOOST_SPEED, userSpeed) else userSpeed

    private fun syncPlaybackSnapshot() {
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val st = exoPlayer.playbackState
        mutableState.update {
            it.copy(
                playing = exoPlayer.isPlaying, buffering = st == Player.STATE_BUFFERING,
                ended = st == Player.STATE_ENDED, positionMs = pos, durationMs = dur,
            )
        }
    }

    private fun collectTracks(tracks: Tracks) {
        val audios = mutableListOf<LocalTrackOption>()
        val subtitles = mutableListOf<LocalTrackOption>()
        var videoFps = mutableState.value.videoFrameRate
        var mode = PlaybackVideoOutputMode.Standard
        tracks.groups.forEachIndexed { groupIndex, group ->
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> appendTracks(groupIndex, group, "音轨", audios)
                C.TRACK_TYPE_TEXT -> appendTracks(groupIndex, group, "字幕", subtitles)
                C.TRACK_TYPE_VIDEO -> for (i in 0 until group.length) {
                    if (!group.isTrackSelected(i)) continue
                    val fmt = group.getTrackFormat(i)
                    if (fmt.frameRate > 0f) videoFps = fmt.frameRate
                    mode = mergeLocalOutputMode(mode, resolveLocalOutputMode(fmt))
                }
            }
        }
        val disabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        mutableState.update { state ->
            val effectiveMode = mergeLocalOutputMode(state.media.outputMode, mode)
            state.copy(
                media = state.media.copy(videoFrameRate = videoFps, outputMode = effectiveMode),
                tracks = state.tracks.copy(audioTracks = audios, subtitleTracks = subtitles, subtitlesDisabled = disabled),
            )
        }
    }

    private fun resolveLocalOutputMode(format: Format): PlaybackVideoOutputMode {
        val transfer = format.colorInfo?.colorTransfer ?: C.COLOR_TRANSFER_SDR
        return when {
            format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> PlaybackVideoOutputMode.DolbyVision
            transfer == C.COLOR_TRANSFER_ST2084 || transfer == C.COLOR_TRANSFER_HLG -> PlaybackVideoOutputMode.Hdr
            else -> PlaybackVideoOutputMode.Standard
        }
    }

    private fun mergeLocalOutputMode(
        current: PlaybackVideoOutputMode,
        detected: PlaybackVideoOutputMode,
    ): PlaybackVideoOutputMode = when {
        current == PlaybackVideoOutputMode.DolbyVision || detected == PlaybackVideoOutputMode.DolbyVision ->
            PlaybackVideoOutputMode.DolbyVision
        current == PlaybackVideoOutputMode.Hdr || detected == PlaybackVideoOutputMode.Hdr ->
            PlaybackVideoOutputMode.Hdr
        else -> PlaybackVideoOutputMode.Standard
    }

    private fun appendTracks(groupIndex: Int, group: Tracks.Group, prefix: String, target: MutableList<LocalTrackOption>) {
        for (trackIndex in 0 until group.length) {
            if (!group.isTrackSupported(trackIndex)) continue
            val format = group.getTrackFormat(trackIndex)
            val label = buildList {
                format.label?.takeIf { it.isNotBlank() }?.let(::add)
                format.language?.takeIf { it.isNotBlank() && it != "und" }?.let(::add)
            }.distinct().joinToString(" · ").ifBlank { "$prefix ${target.size + 1}" }
            target += LocalTrackOption(groupIndex, trackIndex, label, group.isTrackSelected(trackIndex))
        }
    }

    private fun aspectMode(mode: LocalVideoResizeMode): Int = when (mode) {
        LocalVideoResizeMode.Fit -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        LocalVideoResizeMode.Fill -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        LocalVideoResizeMode.Zoom -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }
}
