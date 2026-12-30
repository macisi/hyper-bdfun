package com.aritxonly.teakui.icons

import com.aritxonly.teakui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search

class AdaptiveTeakUIIconsTest {
    @Test fun hyperIconsResolveToMiuixStandard() {
        for (key in TeakIconMapping.entries) {
            assertSame(key.name, key.standard(), key.resolve(ThemeMode.Hyper))
        }
        assertSame(MiuixFamily.ChevronBackward.at(IconWeightBand.Regular), TeakIcons.Hyper.Back)
        assertSame(MiuixFamily.Settings.at(IconWeightBand.Regular), TeakIcons.Hyper.Settings)
    }

    @Test fun explicitWeightAndScalingComposeWithoutChangingIntrinsicSize() {
        assertSame(MiuixFamily.Search.at(IconWeightBand.Regular), TeakIcons.Hyper.Search.enforceWeight(w = 400))
        assertSame(MiuixFamily.Settings.at(IconWeightBand.Medium), TeakIcons.Hyper.Settings.enforceWeight(w = 510))
        assertSame(MiuixFamily.Search.at(IconWeightBand.Medium), TeakIcons.Hyper.Search.scale(.5f).enforceWeight(500).scale(2f))
        val source = TeakIcons.Hyper.Search
        assertSame(source, source.scale(1f))
        assertEquals(source.defaultWidth, source.scale(0f).defaultWidth)
        assertThrows(IllegalArgumentException::class.java) { source.scale(Float.NaN) }
        assertThrows(IllegalArgumentException::class.java) { source.enforceWeight(0) }
    }

    @Test fun fixedDirectoriesAndUpstreamAliasesCanBeReadOutsideComposition() {
        assertSame(MiuixIcons, TeakIcons.miuix)
        assertSame(MiuixIcons.Symbol.Search, TeakIcons.miuix.Symbol.Search)
        assertEquals(LucideIcons.Award, TeakIcons.Hyper.drawables.Award)
        assertEquals(LucideIcons.MonitorPlay, TeakIcons.Hyper.drawables.MonitorPlay)
        assertEquals(LucideIcons.FilePlay, TeakIcons.Hyper.drawables.FilePlay)
        assertEquals(LucideIcons.UserRoundPlus, TeakIcons.Hyper.drawables.UserRoundPlus)
        assertSame(TeakIcons.Hyper, AdaptiveTeakUIIcons.forTheme(ThemeMode.Hyper))
    }
}
