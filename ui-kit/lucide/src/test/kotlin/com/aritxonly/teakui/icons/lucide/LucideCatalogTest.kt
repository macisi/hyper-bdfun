package com.aritxonly.teakui.icons.lucide

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.*
import org.junit.Test

class LucideCatalogTest {
    @Test fun everyExportBuildsInBothWeights() {
        val shapes = mutableSetOf<String>()
        var exports = 0
        for (initial in 'A'..'Z') {
            for (part in 1..99) {
                val name = "com.aritxonly.teakui.icons.lucide.Lucide$initial" + part.toString().padStart(2, '0') + "Kt"
                val chunk = try { Class.forName(name) } catch (_: ClassNotFoundException) { break }
                for (getter in chunk.declaredMethods) {
                    val regular = getter.invoke(null, LucideCatalog.Regular) as ImageVector
                    val bold = getter.invoke(null, LucideCatalog.Bold) as ImageVector
                    assertEquals(regular.name, bold.name)
                    assertTrue(regular.name, regular.root.size > 0 && bold.root.size > 0)
                    shapes += regular.name
                    exports++
                }
            }
        }
        assertEquals(5_384, shapes.size)
        // 四个数字连字符别名与正名产生同一个 Kotlin 拼写。
        assertEquals(5_686, exports)
    }

    @Test fun geometryOpacityAndAliasesSurviveTheWeightChange() {
        assertSame(LucideCatalog.Regular.SquareActivity, LucideCatalog.Regular.ActivitySquare)
        assertEquals(32f, LucideCatalog.Regular.SearchLarge.viewportWidth, 0f)
        val light = LucideCatalog.Regular.Camera.root[0] as VectorPath
        val bold = LucideCatalog.Bold.Camera.root[0] as VectorPath
        assertEquals(light.pathData, bold.pathData)
        assertEquals(1.75f, light.strokeLineWidth, 0f)
        assertEquals(2.30f, bold.strokeLineWidth, 0f)
        val solid = LucideCatalog.Regular.CameraFilled.root[0] as VectorGroup
        assertEquals(.92f, solid.scaleX, 0f)
        val duet = LucideCatalog.Bold.FileMusicDuotone.root
        assertEquals(7, duet.size)
        assertEquals(.15f, (duet[2] as VectorPath).fillAlpha, 0f)
        assertEquals((duet[4] as VectorPath).pathData, (duet[5] as VectorPath).pathData)
    }
}
