package com.aritxonly.bdfun.input

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DismissImeOnScrollTest {
    @Test fun dismissesOnlyOnUserVerticalScrollWhileImeIsVisible() {
        assertTrue(shouldDismissImeOnPreScroll(isUserInput = true, imeVisible = true, deltaY = -12f))
        assertTrue(shouldDismissImeOnPreScroll(isUserInput = true, imeVisible = true, deltaY = 8f))
    }

    @Test fun ignoresWhenImeHiddenProgrammaticScrollOrTinyJitter() {
        assertFalse(shouldDismissImeOnPreScroll(isUserInput = true, imeVisible = false, deltaY = -20f))
        assertFalse(shouldDismissImeOnPreScroll(isUserInput = false, imeVisible = true, deltaY = -20f))
        assertFalse(shouldDismissImeOnPreScroll(isUserInput = true, imeVisible = true, deltaY = 0.2f))
        assertFalse(shouldDismissImeOnPreScroll(isUserInput = true, imeVisible = true, deltaY = 0f))
    }
}
