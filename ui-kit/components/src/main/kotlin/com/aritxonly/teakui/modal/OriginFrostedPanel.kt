@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)

package com.aritxonly.teakui.modal

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.material.originGlassShadow
import com.aritxonly.teakui.material.originGlassWhiteOverlay
import com.aritxonly.teakui.material.originGlassOpacity
import com.aritxonly.teakui.material.originGlassBlur
import com.aritxonly.teakui.material.TeakModalMaterialTuning
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop

internal fun originFrostedPanel(shape: Shape, backdrop: Backdrop, tint: Color,
    tuning: TeakModalMaterialTuning, dark: Boolean): MiuixModalSurface {
    val edge = Color.White.copy(alpha = if (dark) .14f else .58f)
    val surface = if (dark) lerp(tint, Color.Black, .25f) else tint
    val stroke = Brush.verticalGradient(listOf(
        edge,
        edge.copy(alpha = edge.alpha * .5f),
        edge.copy(alpha = edge.alpha * .4f),
    ))
    return MiuixModalSurface(Modifier.originGlassShadow(shape, !dark).drawBackdrop(backdrop, shape = { shape },
        effects = { blur(originGlassBlur(tuning.blurRadiusDp.dp).toPx()) },
        onDrawSurface = {
            drawRect(surface.copy(alpha = originGlassOpacity(tuning.backgroundAlpha)))
            drawRect(originGlassWhiteOverlay(!dark))
        })
        .border(if (dark) .75.dp else 1.dp, stroke, shape), Color.Transparent)
}

@Composable
internal fun OriginDialogContent(title: String?, summary: String?, content: @Composable () -> Unit) {
    val ink = MiuixTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth()) {
        if (title != null) Text(title, Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp),
            color = ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (summary != null) Text(summary, Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            color = ink, fontSize = 16.sp, lineHeight = 22.sp)
        content()
    }
}
