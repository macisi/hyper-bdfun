package com.aritxonly.teakui.material

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape

/** Application roles mapped to the unmodified material primitives from MIUIX PR #423. */
enum class GlassSurfaceRole { Control, FloatingBar, Panel, TopBar }

/** No custom shader/blur/edge parameters are fed into the official presets. */
fun Modifier.officialMiuixGlassMaterial(
    backdrop: Backdrop,
    shape: Shape,
    isDark: Boolean,
    role: GlassSurfaceRole,
    tint: Color = Color.Unspecified,
): Modifier {
    if (shape === HyperSegmentCapsule && role == GlassSurfaceRole.FloatingBar) {
        return officialSegmentGlass(backdrop, isDark)
    }
    val glassShape = when (shape) {
        is GlassShape -> shape
        is CornerBasedShape -> GlassShape(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart)
        RectangleShape -> GlassShape(0.dp)
        // App capsule shapes use half the minimum dimension; CornerSize(50) has that contract.
        else -> GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50))
    }
    val material = when (role) {
        GlassSurfaceRole.Control, GlassSurfaceRole.FloatingBar -> GlassMaterials.puredThinGlass(isDark)
        GlassSurfaceRole.Panel -> GlassMaterials.popupViewGlass(isDark)
        GlassSurfaceRole.TopBar -> GlassMaterials.actionBarMask(isDark)
    }
    val stroke = when (role) {
        GlassSurfaceRole.TopBar -> null
        GlassSurfaceRole.Control -> GlassEdgeStrokes.forTheme(
            isDark = isDark,
            light = GlassEdgeStrokes.SmallLight,
            dark = GlassEdgeStrokes.SmallDark,
        )
        else -> GlassEdgeStrokes.forTheme(isDark)
    }
    return glass(
        backdrop = backdrop,
        shape = glassShape,
        style = GlassDefaults.style(isDark),
        material = material,
        stroke = stroke,
        shading = false,
        tint = tint,
    )
}
