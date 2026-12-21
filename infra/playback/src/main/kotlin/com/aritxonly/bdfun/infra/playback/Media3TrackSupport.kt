@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.aritxonly.bdfun.core.application.PlaybackDashSource
import com.aritxonly.bdfun.core.application.PlaybackDashTrack
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import java.util.concurrent.atomic.AtomicLong

internal class Media3TransferByteCounter(private val counter: AtomicLong) : TransferListener {
    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork) counter.addAndGet(bytesTransferred.toLong())
    }
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
}

internal fun buildMedia3DataSourceFactory(
    appContext: android.content.Context,
    network: PlaybackNetworkMonitor,
    transferListener: TransferListener,
    source: PlaybackSource,
): DataSource.Factory {
    val http = HyperHttpEngineFactory.createFactory(
        context = appContext,
        userAgent = source.userAgent,
        headers = source.headers,
        connectTimeoutMs = 5_000,
        readTimeoutMs = 10_000,
        transferListener = transferListener,
    )
    return PlaybackReplayCache.wrap(
        appContext,
        AlternateDataSource.Factory(
            network.forSource(source.audioUrl),
            DefaultDataSource.Factory(appContext, http),
        ),
    )
}

internal fun buildMedia3Source(source: PlaybackSource, data: DataSource.Factory): MediaSource {
    source.dash?.let { createDashMediaSource(it, data) }?.let { return it }
    val audioUrl = source.audioUrl
    if (source.audioOnly && !audioUrl.isNullOrBlank() && source.dash == null) {
        return ProgressiveMediaSource.Factory(data).createMediaSource(MediaItem.fromUri(audioUrl))
    }
    val video: MediaSource = ProgressiveMediaSource.Factory(data).createMediaSource(MediaItem.fromUri(source.videoUrl))
    return if (audioUrl.isNullOrBlank()) {
        video
    } else {
        MergingMediaSource(
            video,
            ProgressiveMediaSource.Factory(data).createMediaSource(MediaItem.fromUri(audioUrl)),
        )
    }
}

/**
 * 从当前 ExoPlayer 状态读取选中视频轨的真实帧率（`Format.frameRate`）。
 * 优先取解码器实际输入格式 `player.videoFormat`，尚未就绪时从 `currentTracks` 选中视频轨读取；
 * 未知或非法值统一返回 `0f`，由领域层 `normalizeVideoFrameRateHz` 回退合理默认值。
 */
internal fun resolveMedia3VideoFrameRate(
    videoFormat: Format?,
    tracks: Tracks,
    dashQualityId: Int = 0,
): Float {
    val direct = videoFormat?.frameRate ?: Format.NO_VALUE.toFloat()
    if (direct.isFinite() && direct > 0f) return direct

    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_VIDEO || !group.isSelected) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSelected(i)) continue
            val fps = group.getTrackFormat(i).frameRate
            if (fps.isFinite() && fps > 0f) return fps
        }
    }

    if (dashQualityId > 0) {
        val targetId = dashQualityId.toString()
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                if (format.id == targetId && format.frameRate.isFinite() && format.frameRate > 0f) {
                    return format.frameRate
                }
            }
        }
    }
    return 0f
}

/** 更新 [DefaultTrackSelector] 的硬解隧道播放（Tunneled Playback）参数，值不变时不重复触发重选轨。 */
internal fun applyMedia3TunnelingParameters(
    trackSelector: DefaultTrackSelector,
    enabled: Boolean,
) {
    if (trackSelector.parameters.tunnelingEnabled == enabled) return
    trackSelector.setParameters(
        trackSelector.buildUponParameters().setTunnelingEnabled(enabled),
    )
}

/** 首帧前把可选分辨率压到目标档位：否则 ExoPlayer 可能先按最高码率起播再被 override 切下来。 */
internal fun constrainInitialDashVideo(player: ExoPlayer, dash: PlaybackDashSource) {
    val track = dash.videoTracks.firstOrNull { it.id == dash.videoQualityId } ?: return
    if (track.width <= 0 || track.height <= 0) return
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setMaxVideoSize(track.width, track.height)
        .apply {
            if (track.bandwidth > 0) {
                setMaxVideoBitrate(track.bandwidth.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
        }
        .build()
}

/** 在当前 TrackGroup 里找到目标档位并锁定；音频组不碰。 */
internal fun applyDashVideoQualityOverride(
    player: ExoPlayer,
    dashTracks: List<PlaybackDashTrack>,
    qualityId: Int,
    videoEnabled: Boolean,
): Boolean {
    val track = dashTracks.firstOrNull { it.id == qualityId } ?: return false
    val group = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO } ?: return false
    val index = (0 until group.length).indexOfFirst { i ->
        val format = group.getTrackFormat(i)
        format.id == qualityId.toString() ||
            (format.width == track.width && format.height == track.height &&
                (track.bandwidth <= 0 || format.bitrate.toLong() == track.bandwidth))
    }
    if (index < 0) return false
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !videoEnabled)
        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
        .build()
    return true
}

/** 拖动/快进阶段切换为关键帧快切以降低大 GOP 解码能耗，松手恢复精确寻址。 */
internal fun applyMedia3ScrubbingSeekParameters(player: ExoPlayer, scrubbing: Boolean) {
    val target = if (scrubbing) SeekParameters.CLOSEST_SYNC else SeekParameters.EXACT
    if (player.seekParameters != target) player.setSeekParameters(target)
}

/** 在当前 DASH `TrackGroup` 中按音轨偏好原位切换或清除音频覆写。 */
internal fun applyDashAudioPreferenceOverride(
    player: ExoPlayer,
    preference: PlaybackAudioPreference,
): Boolean {
    if (preference == PlaybackAudioPreference.Auto) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .build()
        return true
    }
    for (group in player.currentTracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO) continue
        val index = (0 until group.length).firstOrNull { i ->
            matchesAudioPreference(group.getTrackFormat(i), preference)
        } ?: continue
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
            .build()
        return true
    }
    return false
}

private fun matchesAudioPreference(format: Format, preference: PlaybackAudioPreference): Boolean {
    val id = format.id.orEmpty()
    val mime = format.sampleMimeType.orEmpty().lowercase()
    val codecs = format.codecs.orEmpty().lowercase()
    val isDolby = id.startsWith("dolby-") || mime.contains("eac3") || mime.contains("ac3") ||
        codecs.contains("ec-3") || codecs.contains("ac-3")
    val isHiRes = id.startsWith("flac-") || mime.contains("flac") || codecs.contains("flac")
    return when (preference) {
        PlaybackAudioPreference.Auto -> true
        PlaybackAudioPreference.Dolby -> isDolby
        PlaybackAudioPreference.HiRes -> isHiRes
        PlaybackAudioPreference.Standard -> id == "audio" || (!isDolby && !isHiRes)
    }
}
