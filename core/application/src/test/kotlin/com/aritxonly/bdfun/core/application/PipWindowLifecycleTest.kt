package com.aritxonly.bdfun.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePipHost(
    var alive: Boolean = true,
) : PipWindowHostPort {
    val events = mutableListOf<String>()
    var throwOnPrepare = false

    override val isAlive: Boolean get() = alive

    override fun onPrepareClose(reason: PipCloseReason) {
        events += "prepare:${reason.name}"
        if (throwOnPrepare) error("prepare failed")
    }

    override fun onFinishForClose(reason: PipCloseReason) {
        events += "finish:removeTask=${reason.removeTask}"
    }
}

class PipWindowLifecycleTest {
    @Test fun singleFlightEnterRejectsReentrancyAndRollsBackOnFailure() {
        val registry = PictureInPicturePageRegistry()
        val host = FakePipHost()
        val pip = PipWindowLifecycle(this, registry, host)

        var platformCalls = 0
        assertFalse(pip.requestEnter { platformCalls++; false })
        assertEquals(1, platformCalls)
        assertFalse(pip.state.value.entering)

        assertFalse(pip.requestEnter { error("platform boom") })
        assertFalse(pip.state.value.entering)

        assertTrue(pip.requestEnter { platformCalls++; true })
        assertTrue(pip.state.value.entering)
        // Re-entrant call while entering coalesces without hitting platform again.
        assertTrue(pip.requestEnter { platformCalls++; true })
        assertEquals(2, platformCalls)

        assertEquals(PipModeChangeOutcome.Entered, pip.onModeChanged(inPictureInPicture = true, isActivityStopped = false))
        assertTrue(pip.state.value.inPip)
        assertFalse(pip.state.value.entering)
        assertTrue(pip.requestEnter { platformCalls++; true })
        assertEquals(2, platformCalls)
    }

    @Test fun dismissWhileStoppedRemovesTaskWhileExpandKeepsPageAlive() {
        val registry = PictureInPicturePageRegistry()
        val host = FakePipHost()
        val pip = PipWindowLifecycle(this, registry, host)

        pip.onModeChanged(inPictureInPicture = true, isActivityStopped = false)
        assertEquals(PipModeChangeOutcome.Expanded, pip.onModeChanged(inPictureInPicture = false, isActivityStopped = false))
        assertFalse(pip.state.value.inPip)
        assertTrue(host.events.isEmpty())

        pip.onModeChanged(inPictureInPicture = true, isActivityStopped = false)
        assertEquals(PipModeChangeOutcome.ClosedByDismissal, pip.onModeChanged(inPictureInPicture = false, isActivityStopped = true))
        assertTrue(pip.state.value.closing)
        assertEquals(listOf("prepare:DismissedByUser", "finish:removeTask=true"), host.events)

        // Late callbacks and duplicate closes are ignored once closing latches.
        assertEquals(PipModeChangeOutcome.Ignored, pip.onModeChanged(inPictureInPicture = false, isActivityStopped = true))
        pip.close(PipCloseReason.ReplacedByOtherPage)
        assertEquals(2, host.events.size)
    }

    @Test fun newPageCreatedClosesExistingPipWithoutRemovingTaskAndSurvivesPrepareError() {
        val registry = PictureInPicturePageRegistry()
        val oldOwner = Any()
        val newOwner = Any()
        val oldHost = FakePipHost().apply { throwOnPrepare = true }
        val newHost = FakePipHost()
        val oldPip = PipWindowLifecycle(oldOwner, registry, oldHost)
        val newPip = PipWindowLifecycle(newOwner, registry, newHost)

        oldPip.requestEnter { true }
        try {
            newPip.onPageCreated()
            error("expected prepare error")
        } catch (_: IllegalStateException) {
        }
        assertTrue(oldPip.state.value.closing)
        assertEquals(listOf("prepare:ReplacedByOtherPage", "finish:removeTask=false"), oldHost.events)
        assertTrue(newHost.events.isEmpty())
    }
}
