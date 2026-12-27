package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.live.LiveChatMessage
import com.kyant.shapes.Capsule

/** 直播弹幕富文本：财富牌、粉丝牌、昵称、正文和表情都在同一段落内换行。 */
@Composable
internal fun LiveChatRichText(message: LiveChatMessage) {
    val inline = mutableMapOf<String, InlineTextContent>()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val text = buildAnnotatedString {
        fun badge(key: String, label: String, font: Int, padding: Int, draw: @Composable () -> Unit) {
            val width = measurer.measure(label, TextStyle(fontSize = font.sp, fontWeight = FontWeight.SemiBold)).size.width
            val size = with(density) { (width + padding.dp.toPx()).toSp() }
            inline[key] = InlineTextContent(Placeholder(size, 17.sp, PlaceholderVerticalAlign.TextCenter)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { draw() }
            }
            appendInlineContent(key, label)
        }
        if (message.wealthLevel > 0) badge("wealth", "◆ ${message.wealthLevel}", 10, 16) {
            LiveLevelBadge(message.wealthLevel)
        }
        message.medalName?.takeIf { it.isNotBlank() }?.let { name ->
            val label = if (message.medalLevel > 0) "$name Lv.${message.medalLevel}" else name
            badge("medal", label, 9, 15) { FansMedal(name, message.medalLevel, message.medalColor) }
        }
        if (message.uname.isNotBlank()) withStyle(SpanStyle(color = Color(0xFFAFE4FF))) {
            append(message.uname + "：")
        }
        fun emote(url: String, token: String, height: Int) {
            val key = "face${inline.size}"
            inline[key] = InlineTextContent(Placeholder(height.sp, height.sp, PlaceholderVerticalAlign.TextCenter)) {
                AsyncImage(url, token, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            }
            appendInlineContent(key, token.ifBlank { "表情" })
        }
        val direct = message.emoteUrl
        if (direct != null && message.emotes.isEmpty()) emote(direct, message.text, 34)
        else splitByEmotes(message.text, message.emotes.keys).forEach { part ->
            when (part) {
                is ChatSegment.Text -> append(part.value)
                is ChatSegment.Emote -> {
                    val url = message.emotes[part.token]
                    if (url.isNullOrBlank()) append(part.token)
                    else emote(url, part.token, (message.emoteHeights[part.token] ?: 25).coerceIn(25, 36))
                }
            }
        }
    }
    Text(text, inlineContent = inline, fontSize = 14.4.sp, lineHeight = 21.sp, color = Color.White)
}

@Composable
private fun LiveLevelBadge(level: Int) {
    Text(
        "◆ $level",
        Modifier
            .padding(end = 4.dp)
            .background(Color(0xC349649B), Capsule())
            .padding(horizontal = 5.dp, vertical = 1.dp),
        color = Color.White,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

private sealed interface ChatSegment {
    data class Text(val value: String) : ChatSegment
    data class Emote(val token: String) : ChatSegment
}

/** 按表情 token 把文本切开；token 可能是「[笑]」也可能是不带括号的「笑」。 */
private fun splitByEmotes(text: String, tokens: Set<String>): List<ChatSegment> {
    if (tokens.isEmpty()) return listOf(ChatSegment.Text(text))
    val sorted = tokens.filter { it.isNotBlank() }.sortedByDescending { it.length }
    val result = mutableListOf<ChatSegment>()
    var index = 0
    val buffer = StringBuilder()
    while (index < text.length) {
        val match = sorted.firstOrNull { text.startsWith(it, index) }
        if (match != null) {
            if (buffer.isNotEmpty()) {
                result += ChatSegment.Text(buffer.toString())
                buffer.clear()
            }
            result += ChatSegment.Emote(match)
            index += match.length
        } else {
            buffer.append(text[index])
            index++
        }
    }
    if (buffer.isNotEmpty()) result += ChatSegment.Text(buffer.toString())
    return result
}
