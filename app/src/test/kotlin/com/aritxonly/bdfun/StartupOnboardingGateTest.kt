package com.aritxonly.bdfun

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupOnboardingGateTest {
    @Test fun firstLaunchWithoutExternalIntentOpensOnboarding() {
        assertTrue(shouldLaunchOnboarding(onboardingAcked = false, hasExternalPayload = false, isSystemEntry = false))
    }

    @Test fun acknowledgedUserSkipsOnboardingTrampoline() {
        assertFalse(shouldLaunchOnboarding(onboardingAcked = true, hasExternalPayload = false, isSystemEntry = false))
    }

    @Test fun externalPayloadOrSystemEntrySkipsOnboardingGate() {
        assertFalse(shouldLaunchOnboarding(onboardingAcked = false, hasExternalPayload = true, isSystemEntry = false))
        assertFalse(shouldLaunchOnboarding(onboardingAcked = false, hasExternalPayload = false, isSystemEntry = true))
    }
}
