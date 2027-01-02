package com.aritxonly.teakui.chrome

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/** 三档动效节奏梯队与低动态降级规格预设。 */
object TeakMotionTokens {
    const val MicroDurationMs: Int = 120
    const val MicroDampingRatio: Float = 0.62f
    const val MicroStiffness: Float = 620f

    const val ComponentDurationMs: Int = 240
    const val ComponentDampingRatio: Float = 0.76f
    const val ComponentStiffness: Float = 420f

    const val SceneDurationMs: Int = 380
    const val ReducedMotionFadeDurationMs: Int = 140

    val SceneEasing: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> microSpring(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = MicroDampingRatio,
        stiffness = MicroStiffness,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> microTween(durationMillis: Int = MicroDurationMs): TweenSpec<T> = tween(
        durationMillis = durationMillis,
        easing = LinearOutSlowInEasing,
    )

    fun <T> componentSpring(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = ComponentDampingRatio,
        stiffness = ComponentStiffness,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> componentTween(durationMillis: Int = ComponentDurationMs): TweenSpec<T> = tween(
        durationMillis = durationMillis,
        easing = SceneEasing,
    )

    fun <T> sceneTween(durationMillis: Int = SceneDurationMs): TweenSpec<T> = tween(
        durationMillis = durationMillis,
        easing = SceneEasing,
    )

    fun <T> reducedFadeTween(durationMillis: Int = ReducedMotionFadeDurationMs): TweenSpec<T> = tween(
        durationMillis = durationMillis,
        easing = LinearOutSlowInEasing,
    )

    fun <T> resolveMicroSpec(
        reducedMotion: Boolean,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = if (reducedMotion) snap() else microSpring(visibilityThreshold)

    fun <T> resolveComponentSpec(
        reducedMotion: Boolean,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = if (reducedMotion) reducedFadeTween() else componentSpring(visibilityThreshold)

    fun <T> resolveSceneSpec(
        reducedMotion: Boolean,
        durationMillis: Int = SceneDurationMs,
    ): FiniteAnimationSpec<T> = if (reducedMotion) reducedFadeTween() else sceneTween(durationMillis)
}
