package com.aritxonly.teakui.material

import androidx.compose.ui.graphics.Shape
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle

/** 轨道、滑块和柔光着色器使用同一条连续曲率轮廓。 */
internal val HyperSegmentCapsule: Shape = Capsule(RoundedCornerStyle.Continuous)

/** 折射着色器用同一轮廓计算边界距离，避免短胶囊端部露出圆弧接缝。 */
val TeakLensCapsule: Shape get() = HyperSegmentCapsule
