package com.aritxonly.bdfun.design

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperCornerShapeTest {
    private val density = Density(density = 2f)

    @Test
    fun `single radius matches four-corner constructor`() {
        val uniform = HyperCornerShape(16.dp)
        val explicit = HyperCornerShape(16.dp, 16.dp, 16.dp, 16.dp)
        assertEquals(uniform, explicit)
        assertEquals(uniform.hashCode(), explicit.hashCode())
    }

    @Test
    fun `non-positive size or zero corners falls back to rectangle outline`() {
        val shape = HyperCornerShape(16.dp)
        assertEquals(
            Outline.Rectangle(Rect(0f, 0f, 0f, 100f)),
            shape.createOutline(Size(0f, 100f), LayoutDirection.Ltr, density),
        )
        assertEquals(
            Outline.Rectangle(Rect(0f, 0f, 100f, 80f)),
            HyperCornerShape(0.dp).createOutline(Size(100f, 80f), LayoutDirection.Ltr, density),
        )
    }

    @Test
    fun `resolveRadiiPx converts dp to px and clamps negatives`() {
        val shape = HyperCornerShape(topStart = 12.dp, topEnd = (-4).dp, bottomEnd = 6.dp, bottomStart = 0.dp)
        val radii = shape.resolveRadiiPx(LayoutDirection.Ltr, density)
        assertEquals(ResolvedCornerRadiiPx(24f, 0f, 12f, 0f), radii)
        assertFalse(radii.isAllZero)
        assertTrue(HyperCornerShape((-2).dp).resolveRadiiPx(LayoutDirection.Ltr, density).isAllZero)
    }

    @Test
    fun `rtl mirrors asymmetric start and end corners`() {
        val shape = HyperCornerShape(topStart = 20.dp, topEnd = 4.dp, bottomEnd = 12.dp, bottomStart = 8.dp)
        assertEquals(
            ResolvedCornerRadiiPx(topLeft = 40f, topRight = 8f, bottomRight = 24f, bottomLeft = 16f),
            shape.resolveRadiiPx(LayoutDirection.Ltr, density),
        )
        assertEquals(
            ResolvedCornerRadiiPx(topLeft = 8f, topRight = 40f, bottomRight = 16f, bottomLeft = 24f),
            shape.resolveRadiiPx(LayoutDirection.Rtl, density),
        )
    }
}
