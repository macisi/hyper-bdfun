package com.aritxonly.bdfun

import android.graphics.Bitmap
import android.os.Handler
import android.view.View
import com.aritxonly.bdfun.TeakOneTake.OneTakeRect
import com.itgsa.animation.sharedview.ViewAnimationExtras
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeakOneTakeTest {

    @Test
    fun `resolveOneTakeRadiusPx rounds and clamps to half shorter edge`() {
        assertEquals(0, TeakOneTake.resolveOneTakeRadiusPx(Float.NaN, 200, 120))
        assertEquals(0, TeakOneTake.resolveOneTakeRadiusPx(-12f, 200, 120))
        assertEquals(0, TeakOneTake.resolveOneTakeRadiusPx(16f, 0, 120))
        assertEquals(15, TeakOneTake.resolveOneTakeRadiusPx(14.7f, 200, 120))
        assertEquals(60, TeakOneTake.resolveOneTakeRadiusPx(120f, 200, 120))
    }

    @Test
    fun `resolveOneTakeForegroundColor prefers non-zero explicit color and falls back to window color`() {
        assertEquals(0xFF112233.toInt(), TeakOneTake.resolveOneTakeForegroundColor(0xFF112233.toInt(), 0xFFEEEEEE.toInt()))
        assertEquals(0xFFEEEEEE.toInt(), TeakOneTake.resolveOneTakeForegroundColor(0, 0xFFEEEEEE.toInt()))
        assertEquals(0, TeakOneTake.resolveOneTakeForegroundColor(0, 0))
    }

    @Test
    fun `computeOneTakeCaptureBounds clips to decor screen bounds and converts to window space`() {
        val result = TeakOneTake.computeOneTakeCaptureBounds(
            decorScreenX = 100,
            decorScreenY = 200,
            decorWidth = 1000,
            decorHeight = 2000,
            decorWindowX = 0,
            decorWindowY = 0,
            anchor = OneTakeRect(50, 300, 500, 620),
        )
        assertNotNull(result)
        assertEquals(OneTakeRect(100, 300, 500, 620), result!!.screenBounds)
        assertEquals(OneTakeRect(0, 100, 400, 420), result.windowSrc)
    }

    @Test
    fun `computeOneTakeCaptureBounds returns null when card is outside decor window`() {
        assertNull(
            TeakOneTake.computeOneTakeCaptureBounds(
                decorScreenX = 0,
                decorScreenY = 0,
                decorWidth = 1080,
                decorHeight = 2400,
                decorWindowX = 0,
                decorWindowY = 0,
                anchor = OneTakeRect(1080, 100, 1400, 300),
            ),
        )
    }

    @Test
    fun `parseBoundsCoordinateToken distinguishes window vs screen defaults`() {
        assertEquals("window", TeakOneTake.parseBoundsCoordinateToken("Rect|window"))
        assertEquals("window", TeakOneTake.parseBoundsCoordinateToken("WINDOW"))
        assertEquals("screen", TeakOneTake.parseBoundsCoordinateToken("Rect|screen"))
        assertEquals("screen", TeakOneTake.parseBoundsCoordinateToken(null))
        assertEquals("screen", TeakOneTake.parseBoundsCoordinateToken(""))
    }

    @Test
    fun `supportsAnimTypeExtra inspects vendor animation capabilities safely`() {
        val extras = mapOf(
            ViewAnimationExtras.EXTRA_BACK_ANIM_TYPE to "DEFAULT,NONE,FOLLOW_SYSTEM,EXPLODE_OUT",
        )
        assertTrue(TeakOneTake.supportsAnimTypeExtra(extras, ViewAnimationExtras.EXTRA_BACK_ANIM_TYPE, "FOLLOW_SYSTEM"))
        assertFalse(TeakOneTake.supportsAnimTypeExtra(extras, ViewAnimationExtras.EXTRA_BACK_ANIM_TYPE, "FADE_OUT"))
        assertFalse(TeakOneTake.supportsAnimTypeExtra(null, ViewAnimationExtras.EXTRA_BACK_ANIM_TYPE, "FOLLOW_SYSTEM"))
    }

    @Test
    fun `selectOneTakeBackend prefers SharedView Kit then HyperOS makeScaleUpDown then plain`() {
        assertEquals(OneTakeBackend.SHARED_VIEW_KIT, selectOneTakeBackend(sharedViewSupportedVersion = 10000, hasHyperScaleUpDown = true))
        assertEquals(OneTakeBackend.SHARED_VIEW_KIT, selectOneTakeBackend(sharedViewSupportedVersion = 1, hasHyperScaleUpDown = false))
        assertEquals(OneTakeBackend.HYPER_SCALE_UP_DOWN, selectOneTakeBackend(sharedViewSupportedVersion = 0, hasHyperScaleUpDown = true))
        assertEquals(OneTakeBackend.PLAIN, selectOneTakeBackend(sharedViewSupportedVersion = 0, hasHyperScaleUpDown = false))
    }

    @Test
    fun `hyperScaleUpDown signature matches HyperOS 13-arg makeScaleUpDown contract`() {
        assertEquals(103, HYPER_ANIM_SCALED_THUMB)
        assertEquals(13, HYPER_SCALE_UP_DOWN_PARAM_TYPES.size)
        val intPrimitive = Int::class.javaPrimitiveType!!
        val floatPrimitive = Float::class.javaPrimitiveType!!
        assertArrayEquals(
            arrayOf<Class<*>>(
                View::class.java,
                Bitmap::class.java,
                intPrimitive,
                intPrimitive,
                intPrimitive,
                intPrimitive,
                floatPrimitive,
                Handler::class.java,
                Runnable::class.java,
                Runnable::class.java,
                Runnable::class.java,
                Runnable::class.java,
                intPrimitive,
            ),
            HYPER_SCALE_UP_DOWN_PARAM_TYPES,
        )
    }
}
