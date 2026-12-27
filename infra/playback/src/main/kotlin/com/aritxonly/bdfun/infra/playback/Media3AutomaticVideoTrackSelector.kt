@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.os.SystemClock
import android.util.Pair
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.source.chunk.MediaChunk
import androidx.media3.exoplayer.source.chunk.MediaChunkIterator
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.BaseTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.BandwidthMeter
import com.aritxonly.bdfun.core.domain.AdaptiveVideoQualityInput
import com.aritxonly.bdfun.core.domain.AdaptiveVideoQualityPolicy

internal class Media3AutomaticVideoTrackSelector(
    context: Context,
    private val automatic: Media3AutomaticVideoQuality,
) : DefaultTrackSelector(context, AdaptiveSelectionFactory(automatic)) {
    override fun selectVideoTrack(
        mappedTrackInfo: MappedTrackInfo,
        rendererFormatSupports: Array<Array<IntArray>>,
        mixedMimeTypeSupports: IntArray,
        params: Parameters,
        selectedAudioLanguage: String?,
    ): Pair<ExoTrackSelection.Definition, Int>? {
        val session = automatic.activeSession ?: return super.selectVideoTrack(
            mappedTrackInfo, rendererFormatSupports, mixedMimeTypeSupports, params, selectedAudioLanguage,
        )
        if (C.TRACK_TYPE_VIDEO in params.disabledTrackTypes) return null
        val supported = supportedTracks(mappedTrackInfo, rendererFormatSupports, session)
        val startup = supported.firstOrNull { it.id == session.startupId }
            ?: supported.minByOrNull { it.id }
            ?: return super.selectVideoTrack(
                mappedTrackInfo, rendererFormatSupports, mixedMimeTypeSupports, params, selectedAudioLanguage,
            )
        val group = mappedTrackInfo.getTrackGroups(startup.renderer)[startup.groupIndex]
        val startupFormat = group.getFormat(startup.index)
        val candidates = supported.filter { track ->
            if (track.renderer != startup.renderer || track.groupIndex != startup.groupIndex) return@filter false
            val format = group.getFormat(track.index)
            track == startup || (startup.seamless && track.seamless &&
                startup.decoderCapabilities == track.decoderCapabilities &&
                format.sampleMimeType == startupFormat.sampleMimeType && format.colorInfo == startupFormat.colorInfo)
        }
        session.startSelection(startup.id, candidates.mapTo(HashSet()) { it.id })
        return Pair(ExoTrackSelection.Definition(group, *candidates.map { it.index }.toIntArray()), startup.renderer)
    }

    private fun supportedTracks(
        info: MappedTrackInfo,
        supports: Array<Array<IntArray>>,
        session: Media3AutomaticVideoSession,
    ): List<SupportedTrack> = buildList {
        for (renderer in 0 until info.rendererCount) {
            if (info.getRendererType(renderer) != C.TRACK_TYPE_VIDEO) continue
            val groups = info.getTrackGroups(renderer)
            for (groupIndex in 0 until groups.length) {
                val group = groups[groupIndex]
                for (index in 0 until group.length) {
                    val id = group.getFormat(index).id?.toIntOrNull() ?: continue
                    if (id !in session.tracksById) continue
                    val support = supports[renderer][groupIndex][index]
                    if (RendererCapabilities.getFormatSupport(support) != C.FORMAT_HANDLED) continue
                    add(SupportedTrack(
                        id, renderer, groupIndex, index,
                        seamless = RendererCapabilities.getAdaptiveSupport(support) == RendererCapabilities.ADAPTIVE_SEAMLESS,
                        decoderCapabilities = RendererCapabilities.getDecoderSupport(support) or
                            RendererCapabilities.getHardwareAccelerationSupport(support) or
                            RendererCapabilities.getTunnelingSupport(support),
                    ))
                }
            }
        }
    }

    private data class SupportedTrack(
        val id: Int,
        val renderer: Int,
        val groupIndex: Int,
        val index: Int,
        val seamless: Boolean,
        val decoderCapabilities: Int,
    )
}

private class AdaptiveSelectionFactory(private val automatic: Media3AutomaticVideoQuality) : ExoTrackSelection.Factory {
    private val defaults = AdaptiveTrackSelection.Factory()

    override fun createTrackSelections(
        definitions: Array<out ExoTrackSelection.Definition?>,
        bandwidthMeter: BandwidthMeter,
        mediaPeriodId: MediaPeriodId,
        timeline: Timeline,
    ): Array<ExoTrackSelection?> {
        val defaultSelections = defaults.createTrackSelections(definitions, bandwidthMeter, mediaPeriodId, timeline)
        val session = automatic.activeSession ?: return defaultSelections
        val periodIndex = timeline.getIndexOfPeriod(mediaPeriodId.periodUid)
        if (periodIndex < 0) return defaultSelections
        val period = timeline.getPeriod(periodIndex, Timeline.Period())
        val item = timeline.getWindow(period.windowIndex, Timeline.Window()).mediaItem
        if (!item.hasDashIdentity(session.dash)) return defaultSelections
        definitions.forEachIndexed { index, definition ->
            if (definition != null && definition.group.type == C.TRACK_TYPE_VIDEO && definition.tracks.size > 1) {
                defaultSelections[index] = AdaptiveDashVideoSelection(definition, session)
            }
        }
        return defaultSelections
    }
}

internal class AdaptiveDashVideoSelection(
    definition: ExoTrackSelection.Definition,
    private val session: Media3AutomaticVideoSession,
    private val clockMs: () -> Long = SystemClock::elapsedRealtime,
) : BaseTrackSelection(definition.group, definition.tracks, definition.type) {
    private val indexes = (0 until length).mapNotNull { index ->
        getFormat(index).id?.toIntOrNull()?.let { id -> id to index }
    }.toMap()
    private val policy = AdaptiveVideoQualityPolicy(clockMs())
    private var index = indexes[session.selectedId] ?: 0
    private var speed = 1f
    private var switched = false

    override fun getSelectedIndex(): Int = index
    override fun getSelectionReason(): Int = if (switched) C.SELECTION_REASON_ADAPTIVE else C.SELECTION_REASON_INITIAL
    override fun getSelectionData(): Any? = null
    override fun onPlaybackSpeed(playbackSpeed: Float) { speed = playbackSpeed }

    override fun updateSelectedTrack(
        playbackPositionUs: Long,
        bufferedDurationUs: Long,
        availableDurationUs: Long,
        queue: List<MediaChunk>,
        mediaChunkIterators: Array<out MediaChunkIterator>,
    ) {
        val state = session.runtime
        if (!state.foreground) return
        val now = clockMs()
        val candidates = session.verifiedIds.mapNotNull { id ->
            val index = indexes[id] ?: return@mapNotNull null
            session.tracksById[id]?.takeUnless { isTrackExcluded(index, now) }
        }
        val currentId = getFormat(index).id?.toIntOrNull() ?: return
        val selected = policy.select(AdaptiveVideoQualityInput(
            tracks = candidates,
            currentId = currentId,
            viewport = state.viewport,
            network = state.network,
            recentMediaRatesBps = session.throughput.recentRates(now),
            audioBitrateBps = state.audioBitrateBps,
            speed = speed,
            reserveMs = (bufferedDurationUs.coerceAtLeast(0L) / 1_000 / speed.coerceAtLeast(0.1f)).toLong(),
            rebufferCount = state.rebufferCount,
            nowMs = now,
        ))
        if (selected != currentId) {
            index = indexes.getValue(selected)
            switched = true
            session.onQualitySelected(currentId, selected)
        }
    }

    // 自动升档只影响尚未请求的分片，已经排队和正在下载的内容照常使用。
    override fun evaluateQueueSize(playbackPositionUs: Long, queue: List<MediaChunk>): Int = queue.size

    override fun excludeTrack(index: Int, exclusionDurationMs: Long): Boolean {
        val now = clockMs()
        if (session.verifiedIds.none { id -> indexes[id]?.let { it != index && !isTrackExcluded(it, now) } == true }) return false
        return super.excludeTrack(index, exclusionDurationMs)
    }
}
