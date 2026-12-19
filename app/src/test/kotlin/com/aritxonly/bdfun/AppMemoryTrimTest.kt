package com.aritxonly.bdfun

import android.content.ComponentCallbacks2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@Suppress("DEPRECATION")
class AppMemoryTrimTest {
    @Test fun ignoresNormalRunningModerateLowNoise() {
        val trimmed = mutableListOf<String>()
        assertFalse(shouldTrimAppMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        dispatchAppTrimMemory(
            level = ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE,
            onTrimImage = { trimmed += "image:$it" },
            onTrimPlayerBuffer = { trimmed += "player:$it" },
            onTrimBiliCaches = { trimmed += "bili:$it" },
        )
        assertTrue(trimmed.isEmpty())
    }

    @Test fun uiHiddenAndBackgroundBothDispatchToImagePlayerAndBiliCaches() {
        for (level in listOf(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN, ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)) {
            val trimmed = mutableListOf<String>()
            assertTrue(shouldTrimAppMemory(level))
            dispatchAppTrimMemory(
                level = level,
                onTrimImage = { trimmed += "image:$it" },
                onTrimPlayerBuffer = { trimmed += "player:$it" },
                onTrimBiliCaches = { trimmed += "bili:$it" },
            )
            assertEquals(listOf("image:$level", "player:$level", "bili:$level"), trimmed)
        }
    }

    @Test fun runningCriticalAndCompleteBothTriggerTrimCallbacks() {
        val levels = listOf(
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE,
        )
        for (level in levels) {
            val trimmed = mutableListOf<Int>()
            dispatchAppTrimMemory(
                level = level,
                onTrimImage = { trimmed += it },
                onTrimPlayerBuffer = { trimmed += it },
                onTrimBiliCaches = { trimmed += it },
            )
            assertEquals(listOf(level, level, level), trimmed)
        }
    }
}
