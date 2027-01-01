package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WindowDisplayAdapterPolicyTest {
    @Test
    fun resolvePreferredWindowRefreshRateHzMapsBucketsToPowerEfficientSupportedModes() {
        val phone6090120 = floatArrayOf(60f, 90f, 120f)
        assertEquals(60f, resolvePreferredWindowRefreshRateHz(60f, phone6090120), 0f)
        assertEquals(60f, resolvePreferredWindowRefreshRateHz(30f, phone6090120), 0f)
        assertEquals(60f, resolvePreferredWindowRefreshRateHz(24f, phone6090120), 0f)
        assertEquals(120f, resolvePreferredWindowRefreshRateHz(120f, phone6090120), 0f)

        val ltpoWith24And30 = floatArrayOf(24f, 30f, 60f, 120f)
        assertEquals(24f, resolvePreferredWindowRefreshRateHz(24f, ltpoWith24And30), 0f)

        assertEquals(0f, resolvePreferredWindowRefreshRateHz(0f, phone6090120), 0f)
        assertEquals(0f, resolvePreferredWindowRefreshRateHz(-60f, phone6090120), 0f)
        assertEquals(0f, resolvePreferredWindowRefreshRateHz(Float.NaN, phone6090120), 0f)
        assertEquals(60f, resolvePreferredWindowRefreshRateHz(60f, FloatArray(0)), 0f)
    }
}
