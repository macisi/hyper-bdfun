package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.navigateToSpace
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.design.LocalBdFunTokens
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedCardText(item: FeedItem, expanded: Boolean) {
    val colors = MiuixTheme.colorScheme
    val tokens = LocalBdFunTokens.current
    val context = LocalContext.current

    if (item.moduleTag.isNotBlank()) {
        Text(item.moduleTag, color = tokens.brandText, fontSize = 12.sp,
            modifier = Modifier.padding(top = 8.dp))
    }

    if (item.title.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title.trim(),
            color = colors.onBackground,
            fontSize = 15.5.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Medium,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
    }

    if (item.text.isNotBlank() && !isRedundantVideoCaption(item)) {
        Spacer(Modifier.height(8.dp))
        EmoteText(
            content = EmoteTextContent(
                // 接口正文常以空行结尾；直接渲染会给最后一行再留一整行高度，
                // 看起来就是文字和下面视频中间空了一大块。
                text = item.text.trimEnd(),
                mentions = item.mentions,
                extraEmotes = item.emotes,
            ),
            onMentionClick = { mid -> if (mid > 0) navigateToSpace(context, mid) },
            style = EmoteTextStyle(
                color = colors.onBackground,
                mentionColor = tokens.brandText,
                fontSize = 15.5.sp,
                lineHeight = 23.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 6,
            ),
        )
    }

}

private val whitespaceCollapse = Regex("\\s+")

private fun normalizeFeedCaption(raw: String): String =
    raw.trim().replace(whitespaceCollapse, " ")

/** 正文与视频标题完全一致（且无图文混排/转发/@ 提及）时隐藏重复正文，只留下方标题。 */
internal fun isRedundantVideoCaption(item: FeedItem): Boolean {
    val videoTitle = item.video?.title?.trim().orEmpty()
    if (videoTitle.isEmpty()) return false
    if (item.images.isNotEmpty() || item.orig != null || item.mentions.isNotEmpty() || item.title.isNotBlank()) {
        return false
    }
    return normalizeFeedCaption(item.text) == normalizeFeedCaption(videoTitle)
}
