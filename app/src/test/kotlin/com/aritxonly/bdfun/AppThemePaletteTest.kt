package com.aritxonly.bdfun

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class AppThemePaletteTest {
    @Test fun separateContainersExposeHyperBlueAndBiliPinkPalettes() {
        var firstStyle = 0
        val first = AppThemePalette { firstStyle }
        val second = AppThemePalette { 1 }
        assertEquals(Color(0xFF4A80F7), first.brand)
        assertEquals(Color(0xFFFB7299), second.brand)
        assertEquals(Color(0xFF5786F7), first.brand(dark = true))
        assertEquals(Color(0xFFF06D93), second.brand(dark = true))
        firstStyle = 1
        assertEquals(second.brand, first.brand)
        firstStyle = 0
        assertEquals(Color(0xFF346CE6), first.brandDeep)
        assertEquals(Color(0xFFE05A82), second.brandDeep)
    }

    @Test fun settingsChangeInvalidatesComposeReaderWithoutCrashing() {
        val style = mutableIntStateOf(0)
        val palette = AppThemePalette { style.intValue }
        var invalidations = 0
        val observer = SnapshotStateObserver { it() }
        observer.start()
        try {
            observer.observeReads(Unit, { invalidations++ }) {
                assertEquals(Color(0xFF4A80F7), palette.brand)
            }
            style.intValue = 1
            Snapshot.sendApplyNotifications()
            assertEquals(1, invalidations)
            assertEquals(Color(0xFFFB7299), palette.brand)
        } finally {
            observer.stop()
            observer.clear()
        }
    }
}
