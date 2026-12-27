package com.aritxonly.bdfun.design

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class HyperHapticIntensityTest {
    @Test fun scaleHeJsonIntensityScalesIntegerParametersAndDecimalCurvePoints() {
        val sample = """{"Parameters":{"Intensity":60,"Frequency":80},"Curve":[{"Time":0,"Intensity":0.0},{"Time":10,"Intensity":0.80},{"Time":20,"Intensity":0.40},{"Time":30,"Intensity":0.0}]}"""
        assertEquals(sample, scaleHeJsonIntensity(sample, 1f))
        val soft = scaleHeJsonIntensity(sample, 0.35f)
        assertTrue(soft.contains("\"Intensity\":21"))
        assertTrue(soft.contains("\"Intensity\":0.0"))
        assertTrue(soft.contains("\"Intensity\":0.28"))
        assertTrue(soft.contains("\"Intensity\":0.14"))
        val crisp = scaleHeJsonIntensity(sample, 1.7f)
        assertTrue(crisp.contains("\"Intensity\":100"))
        assertTrue(crisp.contains("\"Intensity\":1.00"))
        assertTrue(crisp.contains("\"Intensity\":0.68"))
        val clamped = scaleHeJsonIntensity("""{"Parameters":{"Intensity":90}}""", 1.7f)
        assertTrue(clamped.contains("\"Intensity\":100"))
    }

    @Test fun scaleHeJsonIntensityKeepsIntegerZeroCurveEndpointsAtZero() {
        // MiHapticHePolicy.serializeHe10 对 0 输出整数 "0"（非 0 才保留两位小数）。
        val sample = """{"Pattern":[{"Event":{"Type":"continuous","Parameters":{"Intensity":54,"Frequency":28},"Curve":[{"Time":0,"Intensity":0},{"Time":10,"Intensity":0.85},{"Time":22,"Intensity":0.40},{"Time":32,"Intensity":0}]}}]}"""
        for (scale in listOf(0.35f, 1.7f)) {
            val scaled = scaleHeJsonIntensity(sample, scale)
            assertEquals(2, Regex("\"Intensity\":0(?![.\\d])").findAll(scaled).count())
            assertTrue(!scaled.contains("\"Intensity\":1,"))
            assertTrue(!scaled.contains("\"Intensity\":1}"))
        }
        val crisp = scaleHeJsonIntensity(sample, 1.7f)
        assertTrue(crisp.contains("\"Intensity\":92"))
        assertTrue(crisp.contains("\"Intensity\":1.00"))
        val soft = scaleHeJsonIntensity(sample, 0.35f)
        assertTrue(soft.contains("\"Intensity\":19"))
        assertTrue(soft.contains("\"Intensity\":0.30"))
    }
}
