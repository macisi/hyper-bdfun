package com.aritxonly.teakui.material

import android.graphics.BitmapShader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.adapter.contourDepthMask

/** Segment 在渐显和翻页期间尺寸通常不变，一张描自真实轮廓的纹理可重复取样。 */
@OptIn(ThemeImplementation::class)
internal class HyperSegmentContourMask {
    private var previousSize = Size.Unspecified
    private lateinit var mask: BitmapShader

    fun at(size: Size, density: Density, direction: LayoutDirection): BitmapShader {
        if (size != previousSize) {
            // 胶囊中心对称，曲率仅由像素宽高决定。
            val path = Path().apply { addOutline(HyperSegmentCapsule.createOutline(size, direction, density)) }
            mask = contourDepthMask(path, Rect(Offset.Zero, size), size.minDimension / 2f)
            previousSize = size
        }
        return mask
    }
}

// 只向胶囊内部作差分，避免在抗锯齿边缘使用轮廓外侧对称的距离值。
internal const val HyperSegmentContourField = """
    uniform shader contourDepth;
    float depthAt(float2 point, float radius) {
        float fraction = 1.0 - contourDepth.eval(point).a;
        return fraction * fraction * radius;
    }
    float3 lensField(float2 point, float2 centered, float2 halfSize, float radius) {
        float reach = min(halfSize.x, halfSize.y);
        float depth = depthAt(point, reach);
        float2 dir = sign(centered);
        float2 stepSize = min(abs(centered), float2(1.5));
        float2 grad = dir * float2(
            (depthAt(point - float2(dir.x * stepSize.x, 0.0), reach) - depth) / max(0.001, stepSize.x),
            (depthAt(point - float2(0.0, dir.y * stepSize.y), reach) - depth) / max(0.001, stepSize.y)
        );
        return float3(grad / max(length(grad), 0.0001), depth);
    }
"""
