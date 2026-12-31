package com.aritxonly.bdfun

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainWideNavigationPolicyTest {
    @Test
    fun phoneAndCompactTabletPortraitStayCentered() {
        assertFalse(usesSplitWideNavigation(wideFoldTopBar = false, widthDp = 394f, heightDp = 853f))
        assertFalse(usesSplitWideNavigation(wideFoldTopBar = true, widthDp = 668f, heightDp = 1069f))
        assertFalse(usesSplitWideNavigation(wideFoldTopBar = true, widthDp = 800f, heightDp = 1280f))
    }

    @Test
    fun landscapeAndExtraWideWindowsUseSplitNavigation() {
        assertTrue(usesSplitWideNavigation(wideFoldTopBar = true, widthDp = 1069f, heightDp = 668f))
        assertTrue(usesSplitWideNavigation(wideFoldTopBar = true, widthDp = 840f, heightDp = 1000f))
        assertTrue(usesSplitWideNavigation(wideFoldTopBar = true, widthDp = 853f, heightDp = 394f))
    }

    @Test
    fun disabledWideFoldTopBarNeverSplits() {
        assertFalse(usesSplitWideNavigation(wideFoldTopBar = false, widthDp = 1280f, heightDp = 800f))
    }
}
