package com.aritxonly.bdfun

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class AppThemePaletteTest {
    @Test fun separateContainersUseUnifiedNeoBrandPalette() {
        var firstStyle = 0
        val first = AppThemePalette { firstStyle }
        val second = AppThemePalette { 1 }
        assertEquals(Color(0xFFE64B3B), first.brand)
        assertEquals(Color(0xFFE64B3B), second.brand)
        firstStyle = 1
        assertEquals(second.brand, first.brand)
        firstStyle = 0
        assertEquals(Color(0xFFC93B2C), first.brandDeep)
        assertEquals(Color(0xFFC93B2C), second.brandDeep)
    }
    @Test fun settingsChangeInvalidatesComposeReaderWithoutCrashing() {
        val style = mutableIntStateOf(0)
        val palette = AppThemePalette { style.intValue }
        var invalidations = 0
        val observer = SnapshotStateObserver { it() }
        observer.start()
        try {
            observer.observeReads(Unit, { invalidations++ }) { assertEquals(Color(0xFFE64B3B), palette.brand) }
            style.intValue = 1
            Snapshot.sendApplyNotifications()
            assertEquals(1, invalidations)
            assertEquals(Color(0xFFE64B3B), palette.brand)
        } finally { observer.stop(); observer.clear() }
    }
}
