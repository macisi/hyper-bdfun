package com.aritxonly.teakui

import androidx.compose.ui.Modifier
import com.aritxonly.teakui.adapter.ThemeImplementation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ThemeImplementation::class)
class SystemMaterialRequestTest {
    private object Outer : Modifier.Element
    private object Inner : Modifier.Element

    @Test fun interactiveUpgradesTheExistingSurfaceInPlace() {
        val existing = Outer.systemMaterial().then(Inner)
        val upgraded = existing.systemMaterial(interactive = true)
        val elements = upgraded.foldIn(listOf<Modifier.Element>()) { list, element -> list + element }
        assertFalse(existing.requestsInteractiveSystemMaterial())
        assertTrue(upgraded.requestsInteractiveSystemMaterial())
        assertEquals(3, elements.size)
        assertSame(Outer, elements.first())
        assertSame(Inner, elements.last())
        assertSame(upgraded, upgraded.systemMaterial().systemMaterial(interactive = true))
    }

    @Test fun nativeSurfaceConsumesFillAndKeepsOnlyRequestedMotion() {
        val base = Outer.then(Inner)
        val static = Outer.systemMaterial().then(Inner)
        val interactive = static.systemMaterial(interactive = true)
        assertFalse(base.requestsSystemMaterial())
        assertTrue(static.requestsSystemMaterial())
        assertTrue(interactive.requestsSystemMaterial())
        assertSame(base, base.consumeSystemMaterial())
        assertEquals(base, static.consumeSystemMaterial())
        assertEquals(base, interactive.consumeSystemMaterial(motionEnabled = false))
        assertEquals(3, interactive.consumeSystemMaterial().foldIn(0) { count, _ -> count + 1 })
    }
}
