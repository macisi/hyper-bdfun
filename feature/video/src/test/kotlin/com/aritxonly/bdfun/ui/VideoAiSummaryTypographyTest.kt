package com.aritxonly.bdfun.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.theme.defaultTextStyles

class VideoAiSummaryTypographyTest {
    @Test
    fun aiSummarySheetTextStylesStayCompactBelowSheetTitle() {
        val base = defaultTextStyles()
        val styled = aiSummarySheetTextStyles(base)

        assertEquals(18.sp, styled.title4.fontSize)
        assertEquals(15.sp, styled.headline1.fontSize)
        assertEquals(12.5.sp, styled.body2.fontSize)
        assertEquals(17.sp, styled.body2.lineHeight)
        assertEquals(13.sp, styled.subtitle.fontSize)
        assertEquals(FontWeight.Medium, styled.subtitle.fontWeight)
        assertEquals(15.sp, styled.button.fontSize)
        assertEquals(FontWeight.Medium, styled.button.fontWeight)

        assertTrue(styled.headline1.fontSize < styled.title4.fontSize)
        assertTrue(styled.body2.fontSize < styled.headline1.fontSize)
        assertTrue(styled.button.fontSize < styled.title4.fontSize)
    }
}
