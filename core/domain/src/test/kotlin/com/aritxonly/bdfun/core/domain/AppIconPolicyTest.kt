package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIconPolicyTest {
    @Test
    fun `normalize clamps unknown values to follow theme`() {
        assertEquals(AppIconPolicy.FollowTheme, AppIconPolicy.normalize(AppIconPolicy.FollowTheme))
        assertEquals(AppIconPolicy.HyperBlue, AppIconPolicy.normalize(AppIconPolicy.HyperBlue))
        assertEquals(AppIconPolicy.BiliPink, AppIconPolicy.normalize(AppIconPolicy.BiliPink))
        assertEquals(AppIconPolicy.FollowTheme, AppIconPolicy.normalize(-1))
        assertEquals(AppIconPolicy.FollowTheme, AppIconPolicy.normalize(3))
        assertEquals(AppIconPolicy.FollowTheme, AppIconPolicy.normalize(99))
    }

    @Test
    fun `resolve follows color style when set to follow theme`() {
        assertEquals(
            AppIconVariant.HyperBlue,
            AppIconPolicy.resolve(AppIconPolicy.FollowTheme, colorStyle = AppIconPolicy.ColorStyleHyperBlue),
        )
        assertEquals(
            AppIconVariant.BiliPink,
            AppIconPolicy.resolve(AppIconPolicy.FollowTheme, colorStyle = AppIconPolicy.ColorStyleBiliPink),
        )
        assertEquals(AppIconVariant.HyperBlue, AppIconPolicy.resolve(-5, colorStyle = AppIconPolicy.ColorStyleHyperBlue))
        assertEquals(AppIconVariant.BiliPink, AppIconPolicy.resolve(42, colorStyle = AppIconPolicy.ColorStyleBiliPink))
    }

    @Test
    fun `resolve honors explicit icon choice regardless of theme color style`() {
        assertEquals(
            AppIconVariant.HyperBlue,
            AppIconPolicy.resolve(AppIconPolicy.HyperBlue, colorStyle = AppIconPolicy.ColorStyleHyperBlue),
        )
        assertEquals(
            AppIconVariant.HyperBlue,
            AppIconPolicy.resolve(AppIconPolicy.HyperBlue, colorStyle = AppIconPolicy.ColorStyleBiliPink),
        )
        assertEquals(
            AppIconVariant.BiliPink,
            AppIconPolicy.resolve(AppIconPolicy.BiliPink, colorStyle = AppIconPolicy.ColorStyleHyperBlue),
        )
        assertEquals(
            AppIconVariant.BiliPink,
            AppIconPolicy.resolve(AppIconPolicy.BiliPink, colorStyle = AppIconPolicy.ColorStyleBiliPink),
        )
    }
}
