package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainNavigationPolicyTest {
    @Test fun autoModeSwitchesMainTabsOnlyOnTablets() {
        assertFalse(MainNavigationPolicy.shouldSwipeSwitchMainTabs(MainNavigationPolicy.SwipeModeAutoTablet, 394))
        assertFalse(MainNavigationPolicy.shouldSwipeSwitchMainTabs(MainNavigationPolicy.SwipeModeAutoTablet, 599))
        assertTrue(MainNavigationPolicy.shouldSwipeSwitchMainTabs(MainNavigationPolicy.SwipeModeAutoTablet, 600))
        assertTrue(MainNavigationPolicy.shouldSwipeSwitchMainTabs(MainNavigationPolicy.SwipeModeAutoTablet, 800))
    }

    @Test fun explicitSwipeModesOverrideScreenSize() {
        assertTrue(MainNavigationPolicy.shouldSwipeSwitchMainTabs(MainNavigationPolicy.SwipeModeAlwaysMain, 394))
        assertFalse(MainNavigationPolicy.shouldSwipeSwitchMainTabs(MainNavigationPolicy.SwipeModeInnerTabs, 800))
        assertFalse(MainNavigationPolicy.shouldSwipeSwitchMainTabs(99, 394))
        assertTrue(MainNavigationPolicy.shouldSwipeSwitchMainTabs(99, 720))
    }

    @Test fun wideDockAlignmentResolvesStartCenterAndEnd() {
        assertEquals(MainNavigationPolicy.WideDockAlignment.Start, MainNavigationPolicy.resolveWideDockAlignment(0))
        assertEquals(MainNavigationPolicy.WideDockAlignment.Center, MainNavigationPolicy.resolveWideDockAlignment(1))
        assertEquals(MainNavigationPolicy.WideDockAlignment.End, MainNavigationPolicy.resolveWideDockAlignment(2))
        assertEquals(MainNavigationPolicy.WideDockAlignment.Start, MainNavigationPolicy.resolveWideDockAlignment(-1))
        assertEquals(MainNavigationPolicy.WideDockAlignment.End, MainNavigationPolicy.resolveWideDockAlignment(5))
    }

    @Test fun swipeTargetUsesDistanceVelocityAndBounds() {
        assertEquals(1, MainNavigationPolicy.resolveMainTabSwipeTarget(0, 0.30f, 0f, 3))
        assertEquals(1, MainNavigationPolicy.resolveMainTabSwipeTarget(0, 0.10f, 1.1f, 3))
        assertEquals(0, MainNavigationPolicy.resolveMainTabSwipeTarget(0, 0.20f, 0.2f, 3))
        assertEquals(0, MainNavigationPolicy.resolveMainTabSwipeTarget(1, 0.68f, 0f, 3))
        assertEquals(0, MainNavigationPolicy.resolveMainTabSwipeTarget(1, 0.90f, -1.0f, 3))
        assertEquals(0, MainNavigationPolicy.resolveMainTabSwipeTarget(0, -0.5f, -2.0f, 3))
        assertEquals(2, MainNavigationPolicy.resolveMainTabSwipeTarget(2, 2.5f, 2.0f, 3))
    }
}
