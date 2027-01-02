package com.aritxonly.teakui.chrome

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.material.MaterialTier
import com.aritxonly.teakui.material.resolveMaterialTier
import com.aritxonly.teakui.material.shouldDrawDiffuseBrandGlow
import com.aritxonly.teakui.material.shouldRunPeriodicShimmer
import com.aritxonly.teakui.theme.tabularNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TeakMotionPolicyTest {
    @Test
    fun dualTrackReducedMotionTruthTableCoversAppToggleAndSystemAnimatorScale() {
        val cases = listOf(
            Triple(true, 1f, false),
            Triple(true, 0.5f, false),
            Triple(true, 1.5f, false),
            Triple(false, 1f, true),
            Triple(true, 0f, true),
            Triple(false, 0f, true),
            Triple(true, -1f, true),
            Triple(true, Float.NaN, true),
            Triple(true, Float.POSITIVE_INFINITY, true),
            Triple(true, Float.NEGATIVE_INFINITY, true),
        )
        cases.forEach { (animationsEnabled, scale, expectedReduced) ->
            assertEquals(
                "isReducedMotion($animationsEnabled, $scale)",
                expectedReduced,
                isReducedMotion(animationsEnabled, scale),
            )
            assertEquals(
                "resolveMotionEnabled($animationsEnabled, $scale)",
                !expectedReduced,
                resolveMotionEnabled(animationsEnabled, scale),
            )
        }
    }

    @Test
    fun teakMotionSyncPreservesSystemZeroScaleAcrossSubsequentInAppSyncs() {
        val previousEnabled = TeakMotion.enabled
        try {
            TeakMotion.sync(animationsEnabled = true, animatorDurationScale = 1f)
            assertTrue(TeakMotion.enabled)

            TeakMotion.sync(animationsEnabled = true, animatorDurationScale = 0f)
            assertFalse(TeakMotion.enabled)

            // In-app settings projection calling sync(true) without scale must not clobber system 0f scale.
            TeakMotion.sync(animationsEnabled = true)
            assertFalse(TeakMotion.enabled)

            TeakMotion.sync(animationsEnabled = true, animatorDurationScale = 1f)
            assertTrue(TeakMotion.enabled)

            TeakMotion.sync(animationsEnabled = false)
            assertFalse(TeakMotion.enabled)
        } finally {
            TeakMotion.sync(animationsEnabled = previousEnabled, animatorDurationScale = 1f)
        }
    }

    @Test
    fun resolveMaterialTierRequiresBothBlurEnabledAndRuntimeShaderSupport() {
        assertEquals(MaterialTier.Advanced, resolveMaterialTier(blurEnabled = true, runtimeShaderSupported = true))
        assertEquals(MaterialTier.Basic, resolveMaterialTier(blurEnabled = true, runtimeShaderSupported = false))
        assertEquals(MaterialTier.Basic, resolveMaterialTier(blurEnabled = false, runtimeShaderSupported = true))
        assertEquals(MaterialTier.Basic, resolveMaterialTier(blurEnabled = false, runtimeShaderSupported = false))
    }

    @Test
    fun motionTokensMaintainThreeTierRhythmOrderingAndNonOvershootReducedFallbacks() {
        assertTrue(TeakMotionTokens.MicroDurationMs in 100..140)
        assertTrue(TeakMotionTokens.SceneDurationMs in 360..420)
        assertTrue(TeakMotionTokens.MicroDurationMs < TeakMotionTokens.ComponentDurationMs)
        assertTrue(TeakMotionTokens.ComponentDurationMs < TeakMotionTokens.SceneDurationMs)
        assertTrue(TeakMotionTokens.MicroStiffness > TeakMotionTokens.ComponentStiffness)
        assertTrue(TeakMotionTokens.MicroDampingRatio < TeakMotionTokens.ComponentDampingRatio)

        assertEquals(0f, TeakMotionTokens.SceneEasing.transform(0f), 0.001f)
        assertEquals(1f, TeakMotionTokens.SceneEasing.transform(1f), 0.001f)
        assertTrue(TeakMotionTokens.SceneEasing.transform(0.5f) > 0.5f)

        val microNormal = TeakMotionTokens.resolveMicroSpec<Float>(reducedMotion = false)
        assertTrue(microNormal is SpringSpec)
        val microSpring = microNormal as SpringSpec
        assertEquals(TeakMotionTokens.MicroDampingRatio, microSpring.dampingRatio, 0.001f)
        assertEquals(TeakMotionTokens.MicroStiffness, microSpring.stiffness, 0.001f)

        val microReduced = TeakMotionTokens.resolveMicroSpec<Float>(reducedMotion = true)
        assertTrue(microReduced is SnapSpec)

        val componentNormal = TeakMotionTokens.resolveComponentSpec<Float>(reducedMotion = false)
        assertTrue(componentNormal is SpringSpec)
        val componentSpring = componentNormal as SpringSpec
        assertEquals(TeakMotionTokens.ComponentDampingRatio, componentSpring.dampingRatio, 0.001f)
        assertEquals(TeakMotionTokens.ComponentStiffness, componentSpring.stiffness, 0.001f)

        val componentReduced = TeakMotionTokens.resolveComponentSpec<Float>(reducedMotion = true)
        assertTrue(componentReduced is TweenSpec)
        assertEquals(TeakMotionTokens.ReducedMotionFadeDurationMs, (componentReduced as TweenSpec).durationMillis)

        val sceneNormal = TeakMotionTokens.resolveSceneSpec<Float>(reducedMotion = false)
        assertTrue(sceneNormal is TweenSpec)
        val sceneTween = sceneNormal as TweenSpec
        assertEquals(TeakMotionTokens.SceneDurationMs, sceneTween.durationMillis)
        assertEquals(TeakMotionTokens.SceneEasing, sceneTween.easing)

        val sceneReduced = TeakMotionTokens.resolveSceneSpec<Float>(reducedMotion = true)
        assertTrue(sceneReduced is TweenSpec)
        assertEquals(TeakMotionTokens.ReducedMotionFadeDurationMs, (sceneReduced as TweenSpec).durationMillis)
    }

    @Test
    fun luminousDegradationPoliciesBlockGlowAndShimmerWhenDegradedOrUnfocused() {
        val visibleGlow = Color(0x80306CF0)
        val zeroAlphaGlow = Color(0x00306CF0)

        assertTrue(shouldDrawDiffuseBrandGlow(MaterialTier.Advanced, visibleGlow))
        assertTrue(shouldDrawDiffuseBrandGlow(MaterialTier.Advanced, Color(0xFF306CF0)))
        assertFalse(shouldDrawDiffuseBrandGlow(MaterialTier.Advanced, Color.Transparent))
        assertFalse(shouldDrawDiffuseBrandGlow(MaterialTier.Advanced, zeroAlphaGlow))
        assertFalse(shouldDrawDiffuseBrandGlow(MaterialTier.Basic, visibleGlow))
        assertFalse(shouldDrawDiffuseBrandGlow(MaterialTier.Basic, Color.Transparent))

        for (tier in MaterialTier.entries) {
            for (reducedMotion in listOf(false, true)) {
                for (windowFocused in listOf(false, true)) {
                    val expected = tier == MaterialTier.Advanced && !reducedMotion && windowFocused
                    assertEquals(
                        "shouldRunPeriodicShimmer($tier, $reducedMotion, $windowFocused)",
                        expected,
                        shouldRunPeriodicShimmer(tier, reducedMotion, windowFocused),
                    )
                }
            }
        }
    }

    @Test
    fun tabularNumbersAppendsTnumIdempotentlyAndPreservesExistingFeatures() {
        assertEquals("tnum", TextStyle.Default.tabularNumbers().fontFeatureSettings)
        assertEquals("tnum", TextStyle(fontFeatureSettings = "   ").tabularNumbers().fontFeatureSettings)
        assertEquals("tnum", TextStyle(fontFeatureSettings = "tnum").tabularNumbers().fontFeatureSettings)
        assertEquals("\"tnum\" 1", TextStyle(fontFeatureSettings = "\"tnum\" 1").tabularNumbers().fontFeatureSettings)
        assertEquals("'tnum'", TextStyle(fontFeatureSettings = "'tnum'").tabularNumbers().fontFeatureSettings)

        val styled = TextStyle(
            color = Color(0xFF13161D),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "ss01",
        )
        val once = styled.tabularNumbers()
        val twice = once.tabularNumbers()

        assertEquals("ss01, tnum", once.fontFeatureSettings)
        assertEquals("ss01, tnum", twice.fontFeatureSettings)
        assertEquals(styled.color, once.color)
        assertEquals(styled.fontSize, once.fontSize)
        assertEquals(styled.fontWeight, once.fontWeight)
    }
}
