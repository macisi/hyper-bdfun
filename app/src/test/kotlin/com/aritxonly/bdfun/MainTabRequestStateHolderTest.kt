package com.aritxonly.bdfun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainTabRequestStateHolderTest {
    @Test fun repeatedRequestsIncrementSequenceAndConsumeClearsTarget() {
        val holder = MainTabRequestStateHolder()
        assertEquals(0, holder.requestSeq)
        assertNull(holder.pendingShortcut)

        holder.requestHome()
        assertTrue(holder.pendingHome)
        assertEquals(1, holder.requestSeq)

        holder.requestHome()
        assertTrue(holder.pendingHome)
        assertEquals(2, holder.requestSeq)

        holder.consumeShortcut()
        assertFalse(holder.pendingHome)
        assertNull(holder.pendingShortcut)

        holder.request(MainTabShortcut.LIVE)
        assertEquals(MainTabShortcut.LIVE, holder.pendingShortcut)
        assertEquals(3, holder.requestSeq)
    }
}
