package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAmbientGlowTest {

    @Test
    fun `computeAmbientGlowGeometry terminates fade inside canvas bounds on phones and tablets`() {
        val phone = computeAmbientGlowGeometry(widthPx = 1080f, heightPx = 1500f, centerYPx = 600f)
        assertEquals(540f, phone.centerX, 0.01f)
        assertEquals(600f, phone.centerY, 0.01f)
        assertTrue(phone.centerY + phone.verticalRadius < 1500f)
        assertEquals(phone.centerY + phone.verticalRadius, phone.centerY + phone.horizontalRadius * phone.scaleY, 0.01f)

        val widePhone = computeAmbientGlowGeometry(widthPx = 1280f, heightPx = 1600f, centerYPx = 700f)
        assertTrue(widePhone.centerY + widePhone.horizontalRadius * widePhone.scaleY < 1600f)
        assertEquals(widePhone.centerY + widePhone.verticalRadius, widePhone.centerY + widePhone.horizontalRadius * widePhone.scaleY, 0.01f)

        val tablet = computeAmbientGlowGeometry(widthPx = 2560f, heightPx = 1800f, centerYPx = 900f)
        assertTrue(tablet.horizontalRadius > tablet.verticalRadius)
        assertTrue(tablet.centerY + tablet.verticalRadius < 1800f)
        assertTrue(tablet.scaleY > 0f && tablet.scaleY < 1f)
        assertEquals(tablet.centerY + tablet.verticalRadius, tablet.centerY + tablet.horizontalRadius * tablet.scaleY, 0.01f)
        assertTrue(tablet.centerY + tablet.horizontalRadius * tablet.scaleY < 1800f)
    }

    @Test
    fun `computeAmbientGlowGeometry clamps centerY inside canvas`() {
        val clamped = computeAmbientGlowGeometry(widthPx = 1080f, heightPx = 800f, centerYPx = 1000f)
        assertEquals(800f, clamped.centerY, 0.01f)
        assertTrue(clamped.verticalRadius >= 1f)
    }
}
