package com.aritxonly.bdfun.infra.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.dash.DashUtil
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.dash.manifest.RangedUri
import com.aritxonly.bdfun.core.application.buildPlaybackDashSource
import com.aritxonly.bdfun.core.application.buildPlaybackPreloadDashSource
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.PlayInfoAudioSpec
import com.aritxonly.bdfun.core.model.video.Quality
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class PlaybackReplayCacheTest {
    @Test fun slowReadSwitchesAtUndeliveredOffsetAndRecoversFromFailedBackup() {
        for (failBackup in listOf(false, true)) {
            val original = "https://primary.invalid/slow-$failBackup"
            val backup = "https://backup.invalid/slow-$failBackup"
            com.aritxonly.bdfun.core.domain.PlaybackAlternates.register(original, backup)
            val opens = mutableListOf<Pair<String, Long>>()
            val samples = mutableListOf<Pair<Long, Long>>()
            val upstream = DataSource.Factory {
                val source = ByteArrayDataSource(ByteArray(16) { it.toByte() })
                object : DataSource by source {
                    override fun open(spec: DataSpec): Long {
                        opens.add(spec.uri.toString() to spec.position)
                        if (failBackup && spec.uri.toString() == backup) throw java.io.IOException("backup failed")
                        return source.open(spec)
                    }
                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1100))
                        return source.read(buffer, offset, minOf(2, length))
                    }
                }
            }
            val monitor = NetworkSampleListener { _, bytes, elapsed -> samples.add(bytes to elapsed); true }
            val factory = AlternateDataSource.Factory(monitor, upstream)
            val spec = DataSpec.Builder().setUri(original).setPosition(3).setLength(4).build()
            assertArrayEquals(byteArrayOf(3, 4, 5, 6), factory.read(spec))
            assertEquals(listOf(original to 3L, backup to 5L) +
                if (failBackup) listOf(original to 5L) else emptyList(), opens)
            assertEquals(2L, samples.first().first)
            assertEquals(1100L, samples.first().second)
        }
    }

    @Test fun connectionFailureKeepsRangeAndReusesBackupForNextSegment() {
        val urls = mutableListOf<String>()
        val original = "https://primary.invalid/stream"
        val backup = "https://backup.invalid/track?token=a%2Fb"
        com.aritxonly.bdfun.core.domain.PlaybackAlternates.register(original, backup)
        val factory = AlternateDataSource.Factory(DataSource.Factory {
            val source = ByteArrayDataSource(ByteArray(32) { it.toByte() })
            object : DataSource by source {
                override fun open(dataSpec: DataSpec): Long {
                    urls.add(dataSpec.uri.toString())
                    if (urls.last() == original) {
                        throw androidx.media3.datasource.HttpDataSource.HttpDataSourceException.createForIOException(
                            java.net.ConnectException(), dataSpec,
                            androidx.media3.datasource.HttpDataSource.HttpDataSourceException.TYPE_OPEN)
                    }
                    return source.open(dataSpec)
                }
            }
        })
        val range = DataSpec.Builder().setUri(original).setPosition(8).setLength(2).build()
        repeat(2) { assertArrayEquals(byteArrayOf(8, 9), factory.read(range)) }
        assertEquals(listOf(original, backup, backup), urls)
    }

    @Test fun shortRangeResumesButUnknownLengthEndsNormally() {
        val original = "https://primary.invalid/short"
        val backup = "https://backup.invalid/complete"
        com.aritxonly.bdfun.core.domain.PlaybackAlternates.register(original, backup)
        val opens = mutableListOf<Long>()
        val factory = AlternateDataSource.Factory(DataSource.Factory {
            val source = ByteArrayDataSource(ByteArray(16) { it.toByte() })
            object : DataSource by source {
                override fun open(dataSpec: DataSpec): Long {
                    opens.add(dataSpec.position)
                    return source.open(if (dataSpec.uri.toString() == original) dataSpec.subrange(0, 2) else dataSpec)
                }
            }
        })
        val range = DataSpec.Builder().setUri(original).setPosition(3)
        assertArrayEquals(byteArrayOf(3, 4), factory.read(range.build()))
        assertArrayEquals(byteArrayOf(3, 4, 5, 6), factory.read(range.setLength(4).build()))
        assertEquals(listOf(3L, 3L, 5L), opens)
    }

    @Test fun interruptedReadResumesAtFirstUndeliveredByte() {
        val original = "https://primary.invalid/partial"
        val backup = "https://backup.invalid/track?ticket=a%2Fb"
        com.aritxonly.bdfun.core.domain.PlaybackAlternates.register(original, backup)
        val ranges = mutableListOf<Pair<Long, Long>>()
        val factory = AlternateDataSource.Factory(DataSource.Factory {
            val source = ByteArrayDataSource(ByteArray(32) { it.toByte() })
            object : DataSource by source {
                lateinit var spec: DataSpec
                var started = false

                override fun open(dataSpec: DataSpec): Long {
                    spec = dataSpec
                    ranges.add(spec.position to spec.length)
                    return source.open(spec)
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    if (started && spec.uri.toString() == original) {
                        throw androidx.media3.datasource.HttpDataSource.HttpDataSourceException.createForIOException(
                            java.net.SocketTimeoutException(), spec,
                            androidx.media3.datasource.HttpDataSource.HttpDataSourceException.TYPE_READ)
                    }
                    started = true
                    return source.read(buffer, offset, minOf(2, length))
                }
            }
        })
        val range = DataSpec.Builder().setUri(original).setPosition(8).setLength(5).build()
        assertArrayEquals(byteArrayOf(8, 9, 10, 11, 12), factory.read(range))
        assertEquals(listOf(8L to 5L, 10L to 3L), ranges)
    }

    @Test fun replayAndSeekReadBufferedBytesWithoutOpeningTheUpstream() {
        val payload = ByteArray(64) { it.toByte() }
        var upstreamOpens = 0
        val upstream = DataSource.Factory {
            val source = ByteArrayDataSource(payload)
            object : DataSource by source {
                override fun open(dataSpec: DataSpec): Long {
                    upstreamOpens++
                    return source.open(dataSpec)
                }
            }
        }
        val factory = PlaybackReplayCache.wrap(RuntimeEnvironment.getApplication(), upstream)
        val uri = Uri.parse("https://example.invalid/replay-cache-test.m4s")
        val first = DataSpec.Builder().setUri(uri).build()
        val replay = first.buildUpon().setPosition(8).setLength(16).build()

        assertArrayEquals(payload, factory.read(first))
        assertArrayEquals(payload.copyOfRange(8, 24), factory.read(replay))
        assertEquals(1, upstreamOpens)
    }

    @Test fun foregroundManifestReusesStartupRepresentationRangesFromPreload() {
        val payload = ByteArray(64) { it.toByte() }
        val opens = mutableListOf<Pair<Long, Long>>()
        val upstream = DataSource.Factory {
            val source = ByteArrayDataSource(payload)
            object : DataSource by source {
                override fun open(dataSpec: DataSpec): Long {
                    opens += dataSpec.position to dataSpec.length
                    return source.open(dataSpec)
                }
            }
        }
        val startup = Quality(
            id = 64, label = "720P", width = 1280, height = 720, frameRate = "30",
            codec = "avc1.640028", videoUrl = "https://example.invalid/video-64.m4s",
            bandwidth = 1_000_000, initRange = "0-7", indexRange = "8-15",
        )
        val info = PlayInfo(
            qualities = listOf(startup.copy(id = 80, videoUrl = "https://example.invalid/video-80.m4s"), startup),
            audioUrl = "https://example.invalid/audio.m4s", fallbackUrl = null, durationMs = 20_000,
            acceptQuality = listOf(80, 64),
            audioSpec = PlayInfoAudioSpec(initRange = "0-7", indexRange = "8-15"),
        )
        val preload = buildPlaybackPreloadDashSource(info, startup, audioOnly = false)!!
        val foreground = buildPlaybackDashSource(info, startup.id)!!
        val preloadRange = dashRange(preload.manifest, startup.id, 16, 16)
        val foregroundRange = dashRange(foreground.manifest, startup.id, 16, 32)
        val context = RuntimeEnvironment.getApplication()
        assertArrayEquals(payload.copyOfRange(16, 32), PlaybackReplayCache.wrap(context, upstream).read(preloadRange))
        assertArrayEquals(payload.copyOfRange(16, 48), PlaybackReplayCache.wrap(context, upstream).read(foregroundRange))
        assertEquals(listOf(16L to 16L, 32L to 16L), opens)
    }

    private fun dashRange(manifest: String, quality: Int, start: Long, length: Long): DataSpec {
        val parser = DashManifestParser()
        val representation = parser.parse(Uri.parse("memory:///video.mpd"), manifest.byteInputStream())
            .getPeriod(0).adaptationSets.first().representations.first { it.format.id == quality.toString() }
        return DashUtil.buildDataSpec(
            representation, representation.baseUrls.first().url,
            RangedUri(null, start, length), 0, emptyMap(),
        )
    }

    private fun DataSource.Factory.read(spec: DataSpec): ByteArray =
        DataSourceInputStream(createDataSource(), spec).use { it.readBytes() }
}
