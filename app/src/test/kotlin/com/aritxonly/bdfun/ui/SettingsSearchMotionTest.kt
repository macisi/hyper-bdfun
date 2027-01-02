package com.aritxonly.bdfun.ui

import androidx.compose.runtime.mutableFloatStateOf
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchMotionTest {
    @Test fun idleListDoesNotKeepAnInvisibleSearchBar() {
        val motion = SettingsSearchMotion(mutableFloatStateOf(0f), mutableFloatStateOf(1f), false)
        assertFalse(motion.hasSearchTitle)
    }

    @Test fun searchBarSurvivesExitUntilMotionSettlesEvenWhenListIsOpaque() {
        val progress = mutableFloatStateOf(0f)
        val alpha = mutableFloatStateOf(1f)
        assertTrue(SettingsSearchMotion(progress, alpha, true).hasSearchTitle)
        progress.floatValue = 0.35f
        val closing = SettingsSearchMotion(progress, alpha, false)
        assertTrue(closing.hasSearchTitle)
        progress.floatValue = 0f
        assertFalse(closing.hasSearchTitle)
    }
}
