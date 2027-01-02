package com.aritxonly.teakui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TeakFloatingTabMotionDeformationTest {

    @Test
    fun springSlideAppliesLiquidStretchAndVerticalSquash() {
        val midFlight = floatingTabDropletDeformation(
            dragVelocityPxPerSecond = 0f,
            springVelocityTabsPerSecond = 4.2f,
            tabWidthPx = 240f,
            position = 0.5f,
            isDragging = false,
            reducedMotion = false,
        )
        assertTrue(midFlight.stretchX > 0.08f)
        assertTrue(midFlight.squashY > 0.01f)
        assertTrue(midFlight.originX > 0.5f)

        val reversed = floatingTabDropletDeformation(
            dragVelocityPxPerSecond = 0f,
            springVelocityTabsPerSecond = -4.2f,
            tabWidthPx = 240f,
            position = 0.5f,
            isDragging = false,
            reducedMotion = false,
        )
        assertTrue(reversed.originX < 0.5f)
    }

    @Test
    fun reducedMotionDisablesDeformation() {
        val reduced = floatingTabDropletDeformation(
            dragVelocityPxPerSecond = 1800f,
            springVelocityTabsPerSecond = 6f,
            tabWidthPx = 240f,
            position = 0.5f,
            isDragging = false,
            reducedMotion = true,
        )
        assertEquals(0f, reduced.stretchX, 0.0001f)
        assertEquals(0f, reduced.squashY, 0.0001f)
        assertEquals(0.5f, reduced.originX, 0.0001f)
    }
}
