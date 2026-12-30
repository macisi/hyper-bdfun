package com.aritxonly.bdfun

import androidx.compose.foundation.lazy.grid.LazyGridState
import com.aritxonly.bdfun.core.domain.HomeChannelPolicy
import com.aritxonly.bdfun.core.model.home.HomeChannel
import com.aritxonly.teakui.chrome.TeakPageScrollState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeChannelRegistryTest {
    private data class ChannelRecorder(
        var busy: Boolean = false,
        var warmCount: Int = 0,
        var refreshCount: Int = 0,
        val scrollState: LazyGridState = LazyGridState(),
        val chrome: TeakPageScrollState = TeakPageScrollState(),
    )

    private fun buildRegistry(): Pair<HomeChannelRegistry, Map<HomeChannel, ChannelRecorder>> {
        val recorders = HomeChannel.entries.associateWith { ChannelRecorder() }
        val keys = mapOf(
            HomeChannel.Recommend to "home",
            HomeChannel.Live to "live",
            HomeChannel.Popular to "popular",
            HomeChannel.Bangumi to "pgc",
            HomeChannel.Cinema to "cinema",
        )
        val slots = HomeChannel.entries.map { channel ->
            val rec = recorders.getValue(channel)
            HomeChannelSlot(
                channel = channel,
                scrollTopKey = keys.getValue(channel),
                scrollState = rec.scrollState,
                chrome = rec.chrome,
                isBusy = { rec.busy },
                ensureLoaded = { rec.warmCount++ },
                requestRefresh = { rec.refreshCount++ },
            )
        }
        return HomeChannelRegistry(slots) to recorders
    }

    @Test
    fun lookupResolvesUniqueTypedSlotsAndScrollTopKeysWithoutMagicInts() {
        val (registry, recorders) = buildRegistry()

        assertEquals(HomeChannel.entries, registry.all.map { it.channel })
        assertEquals("home", registry[HomeChannel.Recommend].scrollTopKey)
        assertEquals("live", registry[HomeChannel.Live].scrollTopKey)
        assertEquals("popular", registry[HomeChannel.Popular].scrollTopKey)
        assertEquals("pgc", registry[HomeChannel.Bangumi].scrollTopKey)
        assertEquals("cinema", registry[HomeChannel.Cinema].scrollTopKey)

        for (channel in HomeChannel.entries) {
            val slot = registry[channel]
            val rec = recorders.getValue(channel)
            assertEquals(channel, slot.channel)
            assertSame(rec.scrollState, slot.scrollState)
            assertSame(rec.chrome, slot.chrome)
        }
    }

    @Test
    fun orderedAndSelectedStayConsistentWithHomeChannelPolicy() {
        val (registry, _) = buildRegistry()
        val enabled = setOf("cinema", "live", "unknown")
        val customOrder = listOf("cinema", "bangumi", "live", "recommend")

        assertEquals(
            HomeChannelPolicy.ordered(enabled, customOrder),
            registry.ordered(enabled, customOrder),
        )
        assertEquals(
            listOf(HomeChannel.Cinema, HomeChannel.Live, HomeChannel.Recommend),
            registry.orderedSlots(enabled, customOrder).map { it.channel },
        )
        assertEquals(
            HomeChannel.Recommend,
            registry.selected(HomeChannel.Bangumi, enabled, customOrder),
        )
        assertEquals(
            HomeChannel.Cinema,
            registry.selected(HomeChannel.Cinema, enabled, customOrder),
        )
    }

    @Test
    fun busyWarmAndRefreshDispatchOnlyToTargetChannel() = runBlocking {
        val (registry, recorders) = buildRegistry()

        recorders.getValue(HomeChannel.Live).busy = true
        assertTrue(registry.isBusy(HomeChannel.Live))
        assertFalse(registry.isBusy(HomeChannel.Recommend))
        assertFalse(registry.isBusy(HomeChannel.Popular))

        registry.requestRefresh(HomeChannel.Bangumi)
        registry.warm(HomeChannel.Cinema)
        registry[HomeChannel.Popular].warm()

        assertEquals(1, recorders.getValue(HomeChannel.Bangumi).refreshCount)
        assertEquals(0, recorders.getValue(HomeChannel.Recommend).refreshCount)
        assertEquals(1, recorders.getValue(HomeChannel.Cinema).warmCount)
        assertEquals(1, recorders.getValue(HomeChannel.Popular).warmCount)
        assertEquals(0, recorders.getValue(HomeChannel.Live).warmCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingChannelSlotFailsFast() {
        val incomplete = HomeChannel.entries
            .filterNot { it == HomeChannel.Cinema }
            .map { channel ->
                HomeChannelSlot(
                    channel = channel,
                    scrollTopKey = channel.key,
                    scrollState = LazyGridState(),
                    chrome = TeakPageScrollState(),
                    isBusy = { false },
                    ensureLoaded = {},
                    requestRefresh = {},
                )
            }
        HomeChannelRegistry(incomplete)
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateChannelSlotFailsFast() {
        val duplicate = HomeChannel.entries.map { channel ->
            HomeChannelSlot(
                channel = channel,
                scrollTopKey = channel.key,
                scrollState = LazyGridState(),
                chrome = TeakPageScrollState(),
                isBusy = { false },
                ensureLoaded = {},
                requestRefresh = {},
            )
        } + HomeChannelSlot(
            channel = HomeChannel.Recommend,
            scrollTopKey = "dup",
            scrollState = LazyGridState(),
            chrome = TeakPageScrollState(),
            isBusy = { false },
            ensureLoaded = {},
            requestRefresh = {},
        )
        HomeChannelRegistry(duplicate)
    }
}
