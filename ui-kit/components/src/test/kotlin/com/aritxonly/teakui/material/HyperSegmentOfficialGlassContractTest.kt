@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package com.aritxonly.teakui.material

import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.internal.edgeStrokeShader

class HyperSegmentOfficialGlassContractTest {
    @Test
    fun officialEdgeShaderContractRemainsValid() {
        assertTrue(HyperSegmentOfficialEdge.contains("uniform shader nativeEdge"))
        assertTrue(HyperSegmentOfficialEdge.contains("uniform float2 halfSize"))
        assertTrue(HyperSegmentOfficialEdge.contains("lensField("))
        assertTrue(GlassDefaults.Extension > 0f)
        for (isDark in listOf(false, true)) {
            val stroke = GlassEdgeStrokes.forTheme(isDark)
            assertTrue(edgeStrokeShader(stroke.peak).source.isNotBlank())
        }
    }
}
