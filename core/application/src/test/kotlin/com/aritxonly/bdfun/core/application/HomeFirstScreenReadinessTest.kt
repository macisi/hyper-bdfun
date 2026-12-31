package com.aritxonly.bdfun.core.application

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFirstScreenReadinessTest {
    @Test fun replacementResetsReadyAndRejectsLateOldSource() = runBlocking {
        val readiness = HomeFirstScreenReadiness()
        val old = MutableStateFlow(false)
        val fresh = MutableStateFlow(false)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            readiness.bind(old, scope)
            old.value = true
            assertTrue(readiness.state.value)

            readiness.clear()
            assertFalse(readiness.state.value)
            old.value = false
            old.value = true
            assertFalse(readiness.state.value)
            readiness.bind(fresh, scope)

            fresh.value = true
            assertTrue(readiness.state.value)
            old.value = false
            assertTrue(readiness.state.value)
        } finally {
            scope.cancel()
        }
    }

    @Test fun clearBeforeFirstBindStaysNotReady() {
        val readiness = HomeFirstScreenReadiness()
        readiness.clear()
        assertFalse(readiness.state.value)
    }
}
