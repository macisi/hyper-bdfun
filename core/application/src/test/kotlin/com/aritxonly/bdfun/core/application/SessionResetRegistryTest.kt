package com.aritxonly.bdfun.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionResetRegistryTest {
    @Test fun lazyResourceIsSkippedUntilInitialized() {
        val registry = SessionResetRegistry()
        var created = 0
        var cleared = 0
        val delegate = registry.lazy({ created++; "value" }) { cleared++ }

        registry.resetAll()
        assertEquals(0, created)
        assertEquals(0, cleared)
        assertFalse(delegate.isInitialized())

        assertEquals("value", delegate.value)
        assertTrue(delegate.isInitialized())
        registry.resetAll()
        assertEquals(1, created)
        assertEquals(1, cleared)
    }

    @Test fun resetRunsRegisteredActionsInOrder() {
        val registry = SessionResetRegistry()
        val events = mutableListOf<String>()
        registry.register("first") { events += it }
        registry.register { events += "second" }
        val third = registry.lazy({ "third" }) { events += it }
        assertEquals("third", third.value)

        registry.resetAll()
        assertEquals(listOf("first", "second", "third"), events)
    }
}
