package com.aritxonly.bdfun.ui

import androidx.compose.ui.unit.IntSize
import com.aritxonly.bdfun.feature.video.presentation.VideoOutputViewport
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerVideoViewportTest {
    @Test
    fun usesContentSurfaceWithoutLetterboxPixels() {
        val surface = VideoOutputViewport(1280, 720, hostWidth = 1280, hostHeight = 900)
        assertEquals(IntSize(1280, 720), fittedVideoViewport(surface, layerSize = null))
    }

    @Test
    fun projectsPortraitLayerAndItsLetterboxUsingTheSameScale() {
        val surface = VideoOutputViewport(1080, 608, hostWidth = 1080, hostHeight = 1920)
        assertEquals(IntSize(540, 304), fittedVideoViewport(surface, IntSize(1080, 960)))
        assertEquals(IntSize.Zero, fittedVideoViewport(surface, IntSize.Zero))
        assertEquals(IntSize.Zero, fittedVideoViewport(null, IntSize(1080, 960)))
    }
}
