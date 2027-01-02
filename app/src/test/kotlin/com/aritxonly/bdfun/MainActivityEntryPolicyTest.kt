package com.aritxonly.bdfun

import org.junit.Assert.assertEquals
import org.junit.Test

class MainActivityEntryPolicyTest {

    @Test
    fun `task root always proceeds regardless of intent source`() {
        assertEquals(
            MainEntryAction.Proceed,
            resolveMainEntryAction(
                isTaskRoot = true,
                isLauncherIntent = true,
                isBroughtToFront = false,
                hasExternalPayload = false,
                isSystemEntry = false,
                alreadyRetargeted = false,
            ),
        )
        assertEquals(
            MainEntryAction.Proceed,
            resolveMainEntryAction(
                isTaskRoot = true,
                isLauncherIntent = false,
                isBroughtToFront = false,
                hasExternalPayload = true,
                isSystemEntry = false,
                alreadyRetargeted = false,
            ),
        )
        assertEquals(
            MainEntryAction.Proceed,
            resolveMainEntryAction(
                isTaskRoot = true,
                isLauncherIntent = false,
                isBroughtToFront = false,
                hasExternalPayload = false,
                isSystemEntry = true,
                alreadyRetargeted = false,
            ),
        )
    }

    @Test
    fun `non-root launcher intent finishes duplicate MainActivity instead of clearing task`() {
        assertEquals(
            MainEntryAction.FinishDuplicateLauncher,
            resolveMainEntryAction(
                isTaskRoot = false,
                isLauncherIntent = true,
                isBroughtToFront = false,
                hasExternalPayload = false,
                isSystemEntry = false,
                alreadyRetargeted = false,
            ),
        )
    }

    @Test
    fun `non-root brought-to-front intent finishes duplicate MainActivity`() {
        assertEquals(
            MainEntryAction.FinishDuplicateLauncher,
            resolveMainEntryAction(
                isTaskRoot = false,
                isLauncherIntent = false,
                isBroughtToFront = true,
                hasExternalPayload = false,
                isSystemEntry = false,
                alreadyRetargeted = false,
            ),
        )
    }

    @Test
    fun `non-root external payload retargets once and proceeds if already retargeted`() {
        assertEquals(
            MainEntryAction.RetargetToRoot,
            resolveMainEntryAction(
                isTaskRoot = false,
                isLauncherIntent = false,
                isBroughtToFront = false,
                hasExternalPayload = true,
                isSystemEntry = false,
                alreadyRetargeted = false,
            ),
        )
        assertEquals(
            MainEntryAction.Proceed,
            resolveMainEntryAction(
                isTaskRoot = false,
                isLauncherIntent = false,
                isBroughtToFront = false,
                hasExternalPayload = true,
                isSystemEntry = false,
                alreadyRetargeted = true,
            ),
        )
    }

    @Test
    fun `non-root system entry retargets once and proceeds if already retargeted`() {
        assertEquals(
            MainEntryAction.RetargetToRoot,
            resolveMainEntryAction(
                isTaskRoot = false,
                isLauncherIntent = false,
                isBroughtToFront = false,
                hasExternalPayload = false,
                isSystemEntry = true,
                alreadyRetargeted = false,
            ),
        )
        assertEquals(
            MainEntryAction.Proceed,
            resolveMainEntryAction(
                isTaskRoot = false,
                isLauncherIntent = false,
                isBroughtToFront = false,
                hasExternalPayload = false,
                isSystemEntry = true,
                alreadyRetargeted = true,
            ),
        )
    }

    @Test
    fun `non-root generic launch retargets once and prevents loop`() {
        assertEquals(
            MainEntryAction.RetargetToRoot,
            resolveMainEntryAction(
                isTaskRoot = false,
                isLauncherIntent = false,
                isBroughtToFront = false,
                hasExternalPayload = false,
                isSystemEntry = false,
                alreadyRetargeted = false,
            ),
        )
        assertEquals(
            MainEntryAction.Proceed,
            resolveMainEntryAction(
                isTaskRoot = false,
                isLauncherIntent = false,
                isBroughtToFront = false,
                hasExternalPayload = false,
                isSystemEntry = false,
                alreadyRetargeted = true,
            ),
        )
    }
}
