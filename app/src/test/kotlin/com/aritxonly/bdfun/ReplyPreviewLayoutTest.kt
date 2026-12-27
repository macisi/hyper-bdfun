package com.aritxonly.bdfun.ui

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ReplyPreviewLayoutTest {
    private val slot = Placeholder(24.sp, 16.sp, PlaceholderVerticalAlign.Center)

    @Test fun shortReplyWithBadgeAndEmoteKeepsLike() {
        val text = buildAnnotatedString {
            append("用户")
            appendInlineContent("badge", "UP")
            append("：")
            appendInlineContent("emote", "[微笑]")
            append("回复内容")
            appendInlineContent("trailing", "赞")
        }
        val slots = text.getStringAnnotations(0, text.length).map {
            AnnotatedString.Range(slot, it.start, it.end)
        }
        val result = fitReplyPreview(text, slots) { candidate, visible ->
            assertEquals(candidate.length, visible.last().end)
            candidate.length <= 10
        }
        assertEquals("用户UP：…赞", result.text)
        assertEquals(listOf("badge", "trailing"), result.getStringAnnotations(0, result.length).map { it.item })
        assertSame(text, fitReplyPreview(text, slots) { _, _ -> true })
    }

    @Test fun explicitLineBreaksStillReserveTrailingSlot() {
        val text = AnnotatedString("甲\n乙\n丙赞")
        val result = fitReplyPreview(text, listOf(AnnotatedString.Range(slot, 5, 6))) { trial, _ ->
            trial.text.lines().size <= 2
        }
        assertEquals("甲\n乙…赞", result.text)
    }
}
