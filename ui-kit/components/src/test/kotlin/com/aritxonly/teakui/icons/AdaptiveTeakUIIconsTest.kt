package com.aritxonly.teakui.icons

import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.icons.lucide.CameraDuotone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*

class AdaptiveTeakUIIconsTest {
    @Test fun hyperIconsResolveToMiuixStandard() {
        for (key in TeakIconMapping.entries) {
            assertSame(key.name, key.standard(), key.resolve(ThemeMode.Hyper))
        }
        assertSame(MiuixIcons.Regular.ChevronBackward, TeakIcons.Hyper.Back)
        assertSame(MiuixIcons.Regular.Settings, TeakIcons.Hyper.Settings)
    }

    @Test fun explicitWeightAndScalingComposeWithoutChangingIntrinsicSize() {
        assertSame(MiuixIcons.Regular.Search, TeakIcons.Hyper.Search.enforceWeight(w = 400))
        assertSame(MiuixIcons.Medium.Settings, TeakIcons.Hyper.Settings.enforceWeight(w = 510))
        assertSame(MiuixIcons.Medium.Search, TeakIcons.Hyper.Search.scale(.5f).enforceWeight(500).scale(2f))
        val source = TeakIcons.Hyper.Search
        assertSame(source, source.scale(1f))
        assertEquals(source.defaultWidth, source.scale(0f).defaultWidth)
        assertThrows(IllegalArgumentException::class.java) { source.scale(Float.NaN) }
        assertThrows(IllegalArgumentException::class.java) { source.enforceWeight(0) }
    }

    @Test fun fixedDirectoriesAndUpstreamAliasesCanBeReadOutsideComposition() {
        assertSame(MiuixIcons, TeakIcons.miuix)
        assertSame(MiuixIcons.Regular.Search, TeakIcons.miuix.Regular.Search)
        assertSame(TeakIcons.Hyper.lucide.CameraDuotone, TeakIcons.Hyper.CameraDuotone)
        assertSame(TeakIcons.Hyper, AdaptiveTeakUIIcons.forTheme(ThemeMode.Hyper))
    }
}
