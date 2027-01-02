package com.aritxonly.bdfun.feature.library.application

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionSelectionTest {
    @Test fun longPressSelectsTappedItemAndClickToggles() {
        val selection = CollectionSelection()
        selection.bind(setOf(7L, 8L))
        selection.begin(7)
        assertEquals(setOf(7L), selection.state.value.checked)
        selection.begin(8)
        assertEquals(setOf(7L), selection.state.value.checked)
        selection.toggle(8)
        assertEquals(setOf(7L, 8L), selection.state.value.checked)
        selection.toggle(8)
        assertEquals(setOf(7L), selection.state.value.checked)
        selection.toggle(99)
        assertEquals(setOf(7L), selection.state.value.checked)
    }

    @Test fun selectAllAndBindingKeepOnlyEligibleCheckedIds() {
        val selection = CollectionSelection()
        selection.bind(setOf(7L, 8L))
        selection.begin(7)
        selection.toggleAll()
        assertEquals(setOf(7L, 8L), selection.state.value.checked)
        selection.bind(setOf(7L))
        assertEquals(setOf(7L), selection.state.value.checked)
        selection.bind(setOf(7L, 8L))
        selection.toggleAll()
        assertEquals(setOf(7L, 8L), selection.state.value.checked)
        selection.close()
        assertFalse(selection.state.value.active)
        assertTrue(selection.state.value.checked.isEmpty())
    }

    @Test fun deleteConfirmationAndPartialFailureKeepRemainingSelection() {
        val selection = CollectionSelection()
        selection.bind(setOf(1L, 2L))
        selection.begin(1)
        selection.toggle(2)
        selection.askDelete()
        assertTrue(selection.state.value.confirming)

        assertEquals(listOf(1L, 2L), selection.beginRemove())
        assertTrue(selection.state.value.busy)
        assertFalse(selection.state.value.confirming)
        assertNull(selection.beginRemove())
        selection.toggle(1)
        selection.toggleAll()
        selection.close()
        assertTrue(selection.state.value.busy)
        assertEquals(setOf(1L, 2L), selection.state.value.checked)

        selection.removeFailed("部分删除失败")
        selection.removeSucceeded(1)
        selection.finishRemove()
        val after = selection.state.value
        assertFalse(after.busy)
        assertTrue(after.active)
        assertTrue(after.confirming)
        assertEquals(setOf(2L), after.checked)
        assertEquals("部分删除失败", after.error)

        selection.askDelete()
        selection.dismissConfirmation()
        assertFalse(selection.state.value.confirming)
    }

    @Test fun dismissConfirmationClearsConfirmingEvenWhenBusy() {
        val selection = CollectionSelection()
        selection.bind(setOf(1L))
        selection.begin(1)
        selection.askDelete()
        assertEquals(listOf(1L), selection.beginRemove())
        selection.askDelete()
        selection.removeFailed("部分删除失败")
        selection.finishRemove()
        selection.dismissConfirmation()
        assertFalse(selection.state.value.confirming)
    }

    @Test fun deletingLastItemClosesEditorAndClearsConfirm() {
        val selection = CollectionSelection()
        selection.bind(setOf(1L))
        selection.begin(1)
        assertEquals(listOf(1L), selection.beginRemove())
        selection.removeSucceeded(1)
        selection.finishRemove()
        val after = selection.state.value
        assertFalse(after.active)
        assertFalse(after.confirming)
        assertTrue(after.checked.isEmpty())
        assertTrue(after.eligible.isEmpty())
    }

    @Test fun concurrentDeleteRequestsOnlyClaimOnce() = runBlocking {
        val selection = CollectionSelection()
        selection.bind(setOf(1L, 2L))
        selection.begin(1)
        val claims = List(64) { async(Dispatchers.Default) { selection.beginRemove() } }.awaitAll()
        assertEquals(1, claims.count { it != null })
        assertNotNull(claims.first { it != null })
        assertTrue(selection.state.value.busy)
    }

    @Test fun bindingWhileBusyCannotDropSelectedIds() {
        val selection = CollectionSelection()
        selection.bind(setOf(1L, 2L))
        selection.begin(1)
        selection.beginRemove()
        selection.bind(setOf(2L))
        assertEquals(setOf(1L, 2L), selection.state.value.eligible)
        selection.finishRemove()
        selection.bind(setOf(2L))
        assertEquals(setOf(2L), selection.state.value.eligible)
        assertEquals(emptySet<Long>(), selection.state.value.checked)
        assertTrue(selection.state.value.active)
    }
}
