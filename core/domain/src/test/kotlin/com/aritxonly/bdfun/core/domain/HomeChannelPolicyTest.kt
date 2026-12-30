package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.home.HomeChannel
import org.junit.Assert.*
import org.junit.Test

class HomeChannelPolicyTest {
    @Test fun recommendedCannotBeDisabledAndUnknownKeysAreIgnored() {
        assertEquals(setOf("recommend"), HomeChannelPolicy.normalize(emptySet()))
        assertEquals(setOf("recommend"), HomeChannelPolicy.normalize(setOf("unknown")))
    }
    @Test fun filteringKeepsStableIdentityAndOrder() {
        val visible = HomeChannelPolicy.visible(setOf("cinema", "live"))
        assertEquals(listOf("recommend", "live", "cinema"), visible.map { it.key })
        assertEquals(listOf(HomeChannel.Recommend, HomeChannel.Live, HomeChannel.Cinema), visible)
    }
    @Test fun removingCurrentChannelFallsBackToRecommend() {
        assertEquals(HomeChannel.Recommend, HomeChannelPolicy.selected(HomeChannel.Cinema, setOf("live")))
        assertEquals(HomeChannel.Cinema, HomeChannelPolicy.selected(HomeChannel.Cinema, setOf("cinema")))
        assertEquals(
            HomeChannel.Bangumi,
            HomeChannelPolicy.selected(
                HomeChannel.Bangumi,
                setOf("bangumi", "live"),
                listOf("bangumi", "recommend", "live"),
            ),
        )
    }
}
