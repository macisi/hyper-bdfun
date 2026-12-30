package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember

private object IdleCardFade : State<Float> {
    override val value = 0f
}

internal class CardFadeStateHolder(initiallyActive: Boolean) {
    val initialAlpha = if (initiallyActive) 1f else 0f
    var started = initiallyActive
        private set

    fun markStarted() { started = true }
}

/** 正常卡片共用静止值。撤销出现过之后保留同一个动画，反向时从当前位置继续。 */
@Composable
internal fun rememberLazyCardFade(active: Boolean, durationMillis: Int): State<Float> {
    val state = remember { CardFadeStateHolder(active) }
    if (!active && !state.started) return IdleCardFade
    val animation = remember { Animatable(state.initialAlpha) }
    SideEffect(state::markStarted)
    LaunchedEffect(active, durationMillis) {
        animation.animateTo(if (active) 1f else 0f, tween(durationMillis, easing = FastOutSlowInEasing))
    }
    return animation.asState()
}
