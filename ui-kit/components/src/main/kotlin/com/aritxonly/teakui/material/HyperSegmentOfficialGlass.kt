@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package com.aritxonly.teakui.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.material.*
import top.yukonga.miuix.kmp.material.internal.edgeStrokeShader
import top.yukonga.miuix.kmp.material.internal.setEdgeStrokeUniforms

// 原生 FloatingBar 使用 puredThinGlass、不折射。原生 mask 会在满半径时退回圆弧，
// 因此只让它绘制矩形底片，由真实轮廓裁切，再用原生 stroke 配方着色。
// 内部 API 契约（edgeStrokeShader / setGlassSilhouetteRadiiUniforms(extension = GlassDefaults.Extension) /
// setEdgeStrokeUniforms）由 HyperSegmentOfficialGlassContractTest 守护，避免 Miuix 升级时静默失配。
internal fun Modifier.officialSegmentGlass(backdrop: Backdrop, isDark: Boolean): Modifier {
    val stroke = GlassEdgeStrokes.forTheme(isDark)
    return clip(HyperSegmentCapsule).drawWithCache {
        if (size.isEmpty()) return@drawWithCache onDrawWithContent { drawContent() }
        val diameter = size.minDimension
        val radius = diameter / 2f
        val native = RuntimeShader(edgeStrokeShader(stroke.peak).source).apply {
            setGlassSilhouetteRadiiUniforms(layoutDirection, Size(diameter, diameter), radius, radius, radius, radius,
                extension = GlassDefaults.Extension)
            setEdgeStrokeUniforms(diameter, diameter, stroke, 1f, this@drawWithCache)
        }
        val light = RuntimeShader(HyperSegmentOfficialEdge).apply {
            setInputShader("nativeEdge", native.asComposeShader())
            setInputShader("contourDepth", HyperSegmentContourMask().at(size, this@drawWithCache, layoutDirection))
            setFloatUniform("halfSize", size.width / 2f, size.height / 2f)
        }.asBrush()
        onDrawWithContent {
            drawContent()
            drawRect(light, blendMode = stroke.blendMode)
        }
    }.glass(backdrop = backdrop, shape = GlassShape(0.dp), style = GlassDefaults.style(isDark),
        material = GlassMaterials.puredThinGlass(isDark), stroke = null, shading = false)
}

// 原生着色器使用离边深度、边缘法线和主题光源。圆形参考面的同法线、同深度点
// 可直接给出相同光照，无需维护另一份 MIUIX 的描边、颜色或光源参数。
internal const val HyperSegmentOfficialEdge = HyperSegmentContourField + """
    uniform shader nativeEdge;
    uniform float2 halfSize;
    half4 main(float2 point) {
        float r = min(halfSize.x, halfSize.y);
        float3 field = lensField(point, point - halfSize, halfSize, r);
        return nativeEdge.eval(float2(r) + field.xy * max(r - field.z, 0.0));
    }
"""
