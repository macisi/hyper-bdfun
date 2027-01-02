package com.aritxonly.bdfun.core.domain

enum class AppIconVariant {
    HyperBlue,
    BiliPink,
}

object AppIconPolicy {
    const val FollowTheme = 0
    const val HyperBlue = 1
    const val BiliPink = 2

    const val ColorStyleHyperBlue = 0
    const val ColorStyleBiliPink = 1

    fun normalize(value: Int): Int = if (value in FollowTheme..BiliPink) value else FollowTheme

    fun resolve(appIcon: Int, colorStyle: Int): AppIconVariant = when (normalize(appIcon)) {
        HyperBlue -> AppIconVariant.HyperBlue
        BiliPink -> AppIconVariant.BiliPink
        else -> if (colorStyle == ColorStyleBiliPink) AppIconVariant.BiliPink else AppIconVariant.HyperBlue
    }
}

val AppearanceSettings.resolvedAppIcon: AppIconVariant
    get() = AppIconPolicy.resolve(appIcon, colorStyle)
