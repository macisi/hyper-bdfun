@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.aritxonly.bdfun.core.application.PlaybackDashSource
import com.aritxonly.bdfun.core.application.PlaybackDashTrack
import com.aritxonly.bdfun.core.application.PlaybackDashTrackResource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DashRepresentationAlignmentTest {
    @Test fun readsOnlyEligibleBoundedRangesAndReusesCachedIndexes() = runBlocking {
        val indexes = linkedMapOf(
            64 to sidx(1_000, 2_000),
            80 to sidx(90_000, 180_000, timescale = 90_000),
            116 to sidx(900, 2_100),
            120 to sidx(1_000, 2_000),
        )
        val dash = PlaybackDashSource("", 64, indexes.map { (id, index) -> track(id, index.size) })
        val opens = mutableListOf<Triple<Int, Long, Long>>()
        val factory = PlaybackReplayCache.wrap(RuntimeEnvironment.getApplication(), DataSource.Factory {
            val source = ByteArrayDataSource { uri -> ByteArray(8) + indexes.getValue(uri.lastPathSegment!!.toInt()) }
            object : DataSource by source {
                override fun open(dataSpec: DataSpec): Long {
                    opens += Triple(dataSpec.uri.lastPathSegment!!.toInt(), dataSpec.position, dataSpec.length)
                    return source.open(dataSpec)
                }
            }
        })
        repeat(2) {
            assertEquals(setOf(64, 80), verifyAlignedDashRepresentations(dash, factory, setOf(64, 80, 116)))
        }
        assertEquals(listOf(64, 80, 116).map { Triple(it, 8L, indexes.getValue(it).size.toLong()) }, opens)
    }

    @Test fun shortReadAndExcessiveIndexDoNotEnableAdaptation() = runBlocking {
        val index = sidx(1_000)
        val dash = PlaybackDashSource("", 64, listOf(track(64, index.size), track(80, index.size), track(120, 65_537)))
        val opened = mutableListOf<Int>()
        val factory = DataSource.Factory {
            ByteArrayDataSource { uri ->
                val id = uri.lastPathSegment!!.toInt()
                opened += id
                ByteArray(8) + if (id == 64) index else index.copyOf(index.size - 1)
            }
        }
        assertEquals(emptySet<Int>(), verifyAlignedDashRepresentations(dash, factory, setOf(64, 80, 120)))
        assertEquals(listOf(64, 80), opened)
    }

    private fun track(id: Int, length: Int): PlaybackDashTrack {
        val resource = PlaybackDashTrackResource("https://example.invalid/alignment/$id", 8, 7L + length, 8L + length)
        return PlaybackDashTrack(id, 1280, 720, 1_000_000L, resource)
    }
}
