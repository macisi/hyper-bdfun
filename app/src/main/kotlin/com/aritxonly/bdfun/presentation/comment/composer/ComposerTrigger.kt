package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.material.GlassMaterialRecipe
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ComposerCapsuleShape = Capsule(RoundedCornerStyle.Continuous)
private val ComposerPillShape = ContinuousCornerShape(23.dp)

@Composable
internal fun ComposerTrigger(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().height(46.dp)
            .then(ComposerCapsuleShape.systemMaterial(interactive = true))
            .composerTriggerClick(onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        ComposerTriggerLabel(label)
    }
}

@Composable
internal fun ComposerTrigger(label: String, onClick: () -> Unit, recipe: GlassMaterialRecipe, backdrop: Backdrop?) {
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    Box(Modifier.fillMaxWidth().composerTriggerClick(onClick)) {
        TeakGlassSurface(
            modifier = Modifier.fillMaxWidth().height(46.dp).systemMaterial(),
            shape = ComposerPillShape,
            recipe = recipe,
            backdrop = backdrop,
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(neoFloatingGlassVeil(isDark)),
                contentAlignment = Alignment.CenterStart,
            ) { ComposerTriggerLabel(label) }
        }
    }
}

@Composable
private fun Modifier.composerTriggerClick(onClick: () -> Unit): Modifier {
    val haptics = rememberTeakHaptics()
    return clickable(interactionSource = null, indication = null) {
        haptics.tap()
        onClick()
    }
}

@Composable
private fun ComposerTriggerLabel(label: String) {
    Text(label, modifier = Modifier.padding(horizontal = 16.dp), style = ComposerTextStyle,
        color = MiuixTheme.colorScheme.onBackgroundVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
