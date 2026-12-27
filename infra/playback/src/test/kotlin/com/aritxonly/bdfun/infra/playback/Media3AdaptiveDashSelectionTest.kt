@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.net.Uri
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.source.chunk.MediaChunk
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import com.aritxonly.bdfun.core.application.PlaybackDashSource
import com.aritxonly.bdfun.core.application.PlaybackDashTrack
import com.aritxonly.bdfun.core.application.PlaybackDashTrackResource
import com.aritxonly.bdfun.core.domain.AdaptiveVideoNetwork
import com.aritxonly.bdfun.core.domain.AdaptiveVideoViewport
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class Media3AdaptiveDashSelectionTest {
    private val tracks = listOf(
        PlaybackDashTrack(64, 1280, 720, 1_200_000, resource("720")),
        PlaybackDashTrack(80, 1920, 1080, 3_000_000, resource("1080")),
    )

    @Test fun switchesOnlyToVerifiedTracksAndKeepsTheQueuedChunks() {
        val session = Media3AutomaticVideoSession(PlaybackDashSource("manifest", 80, tracks), null)
        session.startSelection(80, setOf(64, 80))
        val selection = AdaptiveDashVideoSelection(definition(), session)
        val queue = object : AbstractList<MediaChunk>() {
            override val size = 4
            override fun get(index: Int): MediaChunk = error("Queued chunks should be retained without inspection")
        }
        session.runtime = AdaptiveVideoRuntime(foreground = true, rebufferCount = 1)
        selection.updateSelectedTrack(0, 0, 0, queue, emptyArray())
        assertEquals("80", selection.selectedFormat.id)
        session.acceptVerified(setOf(64, 80))
        session.runtime = session.runtime.copy(rebufferCount = 2)
        selection.updateSelectedTrack(0, 0, 0, queue, emptyArray())
        assertEquals("64", selection.selectedFormat.id)
        assertEquals(4, selection.evaluateQueueSize(0, queue))
    }

    @Test fun throughputExcludesMetadataCacheIncompleteReadsAndOldRoutes() {
        var now = 1_000L
        val tracker = Media3ForegroundVideoRate(mapOf(resource("720").url to 200L)) { now }
        tracker.updateNetwork("wifi", foreground = true)
        val source = ByteArrayDataSource(ByteArray(1))
        fun transfer(url: String, start: Long, length: Long, count: Int, network: Boolean) {
            val spec = DataSpec.Builder().setUri(Uri.parse(url)).setPosition(start).setLength(length).build()
            tracker.onTransferStart(source, spec, network)
            tracker.onBytesTransferred(source, spec, network, count)
            now += 400
            tracker.onTransferEnd(source, spec, network)
        }
        val host = "https://first.example/720"
        transfer(host, 0, 100, 100, true)
        transfer(host, 200, 100_000, 100_000, false)
        transfer(host, 200, 100_000, 80_000, true)
        assertEquals(emptyList<Long>(), tracker.recentRates(now))

        transfer(host, 200, 100_000, 100_000, true)
        assertEquals(listOf(2_000_000L), tracker.recentRates(now))
        transfer("https://second.example/720", 400, 150_000, 150_000, true)
        assertEquals(listOf(3_000_000L), tracker.recentRates(now))
        assertEquals(emptyList<Long>(), tracker.recentRates(now + 10_001))
        tracker.updateNetwork("mobile", foreground = true)
        assertEquals(emptyList<Long>(), tracker.recentRates(now))
    }

    @Test fun confirmedFullViewportCanUpgradeAfterTwoForegroundTransfers() {
        var now = 0L
        val session = Media3AutomaticVideoSession(PlaybackDashSource("manifest", 64, tracks), null) { now }
        session.startSelection(64, setOf(64, 80))
        session.acceptVerified(setOf(64, 80))
        session.runtime = AdaptiveVideoRuntime(
            foreground = true, viewport = AdaptiveVideoViewport(1920, 1080),
            network = AdaptiveVideoNetwork(cellular = false, metered = false), audioBitrateBps = 400_000,
        )
        val selection = AdaptiveDashVideoSelection(definition(), session) { now }
        session.throughput.updateNetwork("wifi", foreground = true)
        val source = ByteArrayDataSource(ByteArray(1))
        val request = DataSpec.Builder().setUri(Uri.parse(resource("720").url)).setPosition(200).setLength(500_000).build()
        now = 15_000L
        repeat(2) {
            session.throughput.onTransferStart(source, request, true)
            session.throughput.onBytesTransferred(source, request, true, 500_000)
            now += 250L
            session.throughput.onTransferEnd(source, request, true)
            selection.updateSelectedTrack(0, 12_000_000, 30_000_000, emptyList(), emptyArray())
            assertEquals(if (it == 0) "64" else "80", selection.selectedFormat.id)
        }
    }

    private fun definition(): ExoTrackSelection.Definition {
        val group = TrackGroup("video", *tracks.map { track ->
            Format.Builder().setId(track.id.toString()).setSampleMimeType(MimeTypes.VIDEO_H264)
                .setAverageBitrate(track.bandwidth.toInt()).build()
        }.toTypedArray())
        return ExoTrackSelection.Definition(group, 0, 1)
    }

    private fun resource(path: String) = PlaybackDashTrackResource(
        "https://first.example/$path", indexStart = 100, indexEndInclusive = 199, firstPossibleMediaByte = 200,
    )
}
