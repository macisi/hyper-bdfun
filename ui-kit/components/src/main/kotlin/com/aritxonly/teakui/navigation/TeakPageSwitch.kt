package com.aritxonly.teakui.navigation

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.spring

/** 供显式使用旧三次方减速补间的调用方复用的时长。 */
const val TeakPageSwitchDurationMs = 350

/** 三次方减速补间。 */
val TeakPageSwitchEasing: Easing = Easing { t ->
    val left = 1f - t
    1f - left * left * left
}

/** 点击分页标签和滑动松手后可复用的弹簧动画。 */
fun TeakPageSwitchSpec(): AnimationSpec<Float> = PageSwitchSpec

// 阻尼比 0.9、周期 0.35 秒，单位质量下的刚度为 (2π / 周期)²。
private val PageSwitchSpec: AnimationSpec<Float> =
    spring(dampingRatio = 0.9f, stiffness = 322.27f)
