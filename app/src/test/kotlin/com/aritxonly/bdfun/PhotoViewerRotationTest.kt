package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoViewerRotationTest {

    @Test fun verticalLongImageReturnsWidthFillTopAlignedTarget() {
        val target = longImageReadModeTarget(
            contentWidth = 1080,
            contentHeight = 5400,
            containerWidth = 1280,
            containerHeight = 2772,
        )
        assertNotNull(target)
        assertEquals(1280f / 1080f, target!!.targetScale, 0.0001f)
        assertEquals(540f, target.focusX, 0.001f)
        assertEquals(0f, target.focusY, 0.001f)
    }

    @Test fun horizontalWideImageReturnsHeightFillLeftAlignedTarget() {
        val target = longImageReadModeTarget(
            contentWidth = 4000,
            contentHeight = 400,
            containerWidth = 1280,
            containerHeight = 2772,
        )
        assertNotNull(target)
        assertEquals(2772f / 400f, target!!.targetScale, 0.0001f)
        assertEquals(0f, target.focusX, 0.001f)
        assertEquals(200f, target.focusY, 0.001f)
    }

    @Test fun normalAspectRatiosReturnNull() {
        assertNull(longImageReadModeTarget(1200, 1600, 1280, 2772))
        assertNull(longImageReadModeTarget(1080, 2400, 1280, 2772))
        assertNull(longImageReadModeTarget(1920, 1080, 1280, 2772))
    }

    @Test fun nonPositiveDimensionsReturnNull() {
        assertNull(longImageReadModeTarget(0, 5400, 1280, 2772))
        assertNull(longImageReadModeTarget(1080, -100, 1280, 2772))
        assertNull(longImageReadModeTarget(1080, 5400, 0, 2772))
        assertNull(longImageReadModeTarget(1080, 5400, 1280, 0))
    }

    @Test fun feedSingleImageKeepsNormalRatiosAndCropsExtremes() {
        assertEquals(1f, feedSingleImageAspect(1.0), 0f)
        assertEquals(9f / 16f, feedSingleImageAspect(0.25), 0f)
        assertEquals(16f / 9f, feedSingleImageAspect(4.0), 0f)
    }
}
