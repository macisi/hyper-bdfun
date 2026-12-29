package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DynamicTabInitialPolicyTest {
    @Test fun initialTabFollowsOrderByDefaultAndSelectsConfiguredTabWhenEnabled() {
        val enabled = setOf("all", "video", "pgc")
        val order = listOf("video", "all", "pgc")
        assertEquals("video", DynamicTabPolicy.initialKey(enabled, order, 0))
        assertEquals("all", DynamicTabPolicy.initialKey(enabled, order, 1))
        assertEquals("video", DynamicTabPolicy.initialKey(enabled, order, 2))
        assertEquals("pgc", DynamicTabPolicy.initialKey(enabled, order, 3))
    }

    @Test fun hiddenOrOutOfRangeInitialTabFallsBackToFirstOrderedTab() {
        val enabled = setOf("all", "video")
        val order = listOf("video", "all", "pgc")
        assertEquals("video", DynamicTabPolicy.initialKey(enabled, order, 3))
        assertEquals("video", DynamicTabPolicy.initialKey(enabled, order, 9))
    }
}
