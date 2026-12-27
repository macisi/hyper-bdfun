package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SurfaceBlurRegionPolicyTest {
    private val surface = WindowBoundsRect(left = 100f, top = 50f, right = 1100f, bottom = 650f)

    @Test
    fun projectsRightSideDrawerClippedToSurfaceWithUniformAndAsymmetricCorners() {
        val request = WindowOverlayBlurRequest(
            overlayInWindow = WindowBoundsRect(left = 700f, top = 0f, right = 1180f, bottom = 700f),
            corners = BlurCornerRadiiPx(
                topStart = 56f,
                topEnd = 0f,
                bottomEnd = 0f,
                bottomStart = 56f,
            ),
            blurRadiusPx = 48f,
            alpha = 1f,
        )

        val spec = projectToSurfaceBlurRegion(request, surface)
        assertNotNull(spec)
        spec!!
        assertEquals(600f, spec.left, 0.01f)
        assertEquals(0f, spec.top, 0.01f)
        assertEquals(1000f, spec.right, 0.01f)
        assertEquals(600f, spec.bottom, 0.01f)
        assertArrayEquals(
            floatArrayOf(56f, 56f, 0f, 0f, 0f, 0f, 56f, 56f),
            spec.toEightFloatRadii(),
            0.01f,
        )
        assertEquals(48f, spec.blurRadiusPx, 0.01f)
        assertEquals(1f, spec.alpha, 0.01f)
    }

    @Test
    fun cullsOffSurfaceZeroBlurOrTooTinyRegions() {
        val outside = WindowOverlayBlurRequest(
            overlayInWindow = WindowBoundsRect(left = 1105f, top = 100f, right = 1300f, bottom = 300f),
            corners = BlurCornerRadiiPx.uniform(20f),
            blurRadiusPx = 32f,
        )
        assertNull(projectToSurfaceBlurRegion(outside, surface))

        val zeroBlur = WindowOverlayBlurRequest(
            overlayInWindow = WindowBoundsRect(left = 200f, top = 100f, right = 400f, bottom = 200f),
            corners = BlurCornerRadiiPx.uniform(20f),
            blurRadiusPx = 0.2f,
        )
        assertNull(projectToSurfaceBlurRegion(zeroBlur, surface))

        val transparent = zeroBlur.copy(blurRadiusPx = 24f, alpha = 0f)
        assertNull(projectToSurfaceBlurRegion(transparent, surface))
    }

    @Test
    fun clampsCapsuleCornerRadiiToHalfOfShortestEdgeAndQuantizes() {
        val capsule = WindowOverlayBlurRequest(
            overlayInWindow = WindowBoundsRect(left = 200.1f, top = 100.2f, right = 360.3f, bottom = 140.4f),
            corners = BlurCornerRadiiPx.uniform(999f),
            blurRadiusPx = 24.3f,
            alpha = 0.991f,
        )
        val spec = projectToSurfaceBlurRegion(capsule, surface)!!
        // localTop=50.0, localBottom=90.5 -> height=40.5 -> maxCorner=20.25f
        assertEquals(20.25f, spec.topStartRadiusPx, 0.01f)
        assertEquals(20.25f, spec.bottomEndRadiusPx, 0.01f)
        assertEquals(24.5f, spec.blurRadiusPx, 0.01f)
        assertEquals(1.0f, spec.alpha, 0.01f)
    }

    @Test
    fun fadingBlurRegionIsDroppedOncePanelBecomesTransparent() {
        val panel = WindowOverlayBlurRequest(
            overlayInWindow = WindowBoundsRect(left = 700f, top = 0f, right = 1100f, bottom = 650f),
            corners = BlurCornerRadiiPx.uniform(28f),
            blurRadiusPx = 28f,
            alpha = 0.5f,
        )
        assertEquals(0.5f, projectToSurfaceBlurRegion(panel, surface)!!.alpha, 0.01f)
        // 面板退场进度归零后，模糊请求不再投影到 Surface，硬件模糊随面板一起清空。
        assertNull(projectToSurfaceBlurRegion(panel.copy(alpha = 0f), surface))
        assertNull(projectToSurfaceBlurRegion(panel.copy(alpha = 0.01f), surface))
    }
}
