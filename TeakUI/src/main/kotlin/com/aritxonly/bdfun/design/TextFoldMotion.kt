package com.aritxonly.bdfun.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import com.aritxonly.teakui.chrome.TeakMotion

val TextFoldEasing = CubicBezierEasing(0.25f, 0.08f, 0.23f, 1f)

@Composable
fun textFoldProgress(expanded: Boolean): Float {
    val duration = if (!TeakMotion.enabled) 0 else if (expanded) 340 else 270
    return animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(duration, easing = TextFoldEasing),
        label = "textFold",
    ).value
}
