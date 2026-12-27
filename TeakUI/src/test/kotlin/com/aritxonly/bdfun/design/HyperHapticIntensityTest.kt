package com.aritxonly.bdfun.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperHapticIntensityTest {
    @Test fun presetKeysShiftDownForSoftAndUpForCrisp() {
        assertEquals("popup_light", adjustPresetKeyForIntensity("popup_normal", 0))
        assertEquals("mesh_light", adjustPresetKeyForIntensity("mesh_normal", 0))
        assertEquals("tap_light", adjustPresetKeyForIntensity("hold", 0))
        assertEquals("tap_light", adjustPresetKeyForIntensity("tap_light", 1))
        assertEquals("popup_normal", adjustPresetKeyForIntensity("popup_normal", 1))
        assertEquals("tap_normal", adjustPresetKeyForIntensity("tap_light", 2))
        assertEquals("flick_normal", adjustPresetKeyForIntensity("flick_light", 2))
        assertEquals("gear_heavy", adjustPresetKeyForIntensity("gear_light", 2))
        assertEquals("mesh_heavy", adjustPresetKeyForIntensity("mesh_normal", 2))
        assertEquals("popup_heavy", adjustPresetKeyForIntensity("popup_normal", 2))
    }

    @Test fun scaleHeJsonIntensityScalesIntegersOnlyAndPreservesCurveEndpoints() {
        val sample = """{"Parameters":{"Intensity":60,"Frequency":80},"Curve":[{"Time":0,"Intensity":0.0},{"Time":10,"Intensity":0.85},{"Time":20,"Intensity":0.0}]}"""
        assertEquals(sample, scaleHeJsonIntensity(sample, 1f))
        val soft = scaleHeJsonIntensity(sample, 0.65f)
        assertTrue(soft.contains("\"Intensity\":39"))
        assertTrue(soft.contains("\"Intensity\":0.0"))
        assertTrue(soft.contains("\"Intensity\":0.85"))
        val crisp = scaleHeJsonIntensity(sample, 1.35f)
        assertTrue(crisp.contains("\"Intensity\":81"))
        val clamped = scaleHeJsonIntensity("""{"Parameters":{"Intensity":90}}""", 1.35f)
        assertTrue(clamped.contains("\"Intensity\":100"))
    }

    @Test fun scaleHeJsonIntensityKeepsIntegerZeroCurveEndpointsAtZero() {
        // MiHapticHePolicy.serializeHe10 对 0 输出整数 "0"（非 0 才保留两位小数）。
        val sample = """{"Pattern":[{"Event":{"Type":"continuous","Parameters":{"Intensity":54,"Frequency":28},"Curve":[{"Time":0,"Intensity":0},{"Time":10,"Intensity":0.85},{"Time":22,"Intensity":0.40},{"Time":32,"Intensity":0}]}}]}"""
        for (scale in listOf(0.65f, 1.35f)) {
            val scaled = scaleHeJsonIntensity(sample, scale)
            assertEquals(2, Regex("\"Intensity\":0(?![.\\d])").findAll(scaled).count())
            assertTrue(scaled.contains("\"Intensity\":0.85"))
            assertTrue(scaled.contains("\"Intensity\":0.40"))
            assertTrue(!scaled.contains("\"Intensity\":1,"))
            assertTrue(!scaled.contains("\"Intensity\":1}"))
        }
        assertTrue(scaleHeJsonIntensity(sample, 1.35f).contains("\"Intensity\":73"))
        assertTrue(scaleHeJsonIntensity(sample, 0.65f).contains("\"Intensity\":35"))
    }
}
