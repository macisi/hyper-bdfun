package com.aritxonly.bdfun.infra.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.extractor.FlacStreamMetadata

/** 由 app 仅在 debug 注入；不记录 URL、请求头、账号和媒体标识。 */
internal class PlaybackDiagnostics(context: android.content.Context, private val write: (String) -> Unit) : AnalyticsListener {
    private val power = context.getSystemService(android.os.PowerManager::class.java)
    private var lastSampleMs = 0L
    private var lastBandwidthMs = 0L

    fun sample(player: ExoPlayer, transferredBytes: Long) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSampleMs < 5_000) return
        lastSampleMs = now
        write("sample state=${player.playbackState} intent=${player.playWhenReady} " +
            "playing=${player.isPlaying} loading=${player.isLoading} position=${player.currentPosition} " +
            "bufferMs=${player.totalBufferedDuration} speed=${player.playbackParameters.speed} " +
            "videoSelected=${player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)} " +
            "suppression=${player.playbackSuppressionReason} screen=${power.isInteractive} " +
            "idle=${power.isDeviceIdleMode} powerSave=${power.isPowerSaveMode} networkBytes=$transferredBytes")
    }

    override fun onBandwidthEstimate(eventTime: AnalyticsListener.EventTime, totalLoadTimeMs: Int,
        totalBytesLoaded: Long, bitrateEstimate: Long) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBandwidthMs < 5_000) return
        lastBandwidthMs = now
        write("transfer elapsedMs=$totalLoadTimeMs bytes=$totalBytesLoaded estimate=$bitrateEstimate")
    }

    override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
        write("droppedFrames=$droppedFrames elapsedMs=$elapsedMs")
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        val id = format.id?.toIntOrNull()?.toString() ?: "-"
        write("videoFormat id=$id width=${format.width} height=${format.height}")
    }

    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        write("audioFormat mime=${format.sampleMimeType.diagnosticAudioValue()} " +
            "codecs=${format.codecs.diagnosticAudioValue()} sampleRate=${format.sampleRate} " +
            "channelCount=${format.channelCount} pcmEncoding=${format.pcmEncoding}")
        if (format.sampleMimeType == MimeTypes.AUDIO_FLAC) {
            format.initializationData.singleOrNull()?.takeIf { it.size >= 42 }?.let {
                val stream = FlacStreamMetadata(it, 8)
                write("flacStreamInfo sampleRate=${stream.sampleRate} " +
                    "channelCount=${stream.channels} bitsPerSample=${stream.bitsPerSample}")
            }
        }
    }

    override fun onTracksChanged(eventTime: AnalyticsListener.EventTime, tracks: Tracks) {
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSelected(index)) continue
                val id = group.getTrackFormat(index).id
                if (id != null && dashAudioRepresentationPattern.matches(id)) write("audioRepresentation=$id")
            }
        }
    }

    override fun onAudioDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        write("audioDecoder=${decoderName.diagnosticAudioValue()}")
    }

    override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int,
        bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
        write("audioUnderrun bytes=$bufferSize bufferMs=$bufferSizeMs sinceFeedMs=$elapsedSinceLastFeedMs")
    }

    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        write("phase=$state")
    }

    override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: androidx.media3.common.PlaybackException) {
        val cause = error.cause
        val message = sanitizeDiagnosticMessage(cause?.message ?: error.message)
        val frames = cause?.stackTrace
            ?.take(6)
            ?.joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
            .orEmpty()
        write("error=${error.errorCodeName} cause=${cause?.javaClass?.name} msg=$message stack=$frames")
    }
}

private val dashAudioRepresentationPattern = Regex("audio|(?:flac|dolby)-[0-9]{1,8}")
private val diagnosticAudioValuePattern = Regex("[A-Za-z0-9][A-Za-z0-9._/+-]{0,79}")

private fun String?.diagnosticAudioValue(): String =
    this?.takeIf(diagnosticAudioValuePattern::matches) ?: "-"

internal fun sanitizeDiagnosticMessage(raw: String?): String =
    raw.orEmpty()
        .replace(Regex("https?://\\S+"), "[url]")
        .replace(Regex("[\\r\\n]+"), " ")
        .take(240)
