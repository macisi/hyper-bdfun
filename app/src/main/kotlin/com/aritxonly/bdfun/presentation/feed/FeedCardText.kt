package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.bdfun.navigateToSpace
import com.aritxonly.bdfun.navigateToTopic
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedCardText(item: FeedItem, expanded: Boolean) {
    val colors = MiuixTheme.colorScheme
    val tokens = LocalBdFunTokens.current
    val context = LocalContext.current

    if (item.moduleTag.isNotBlank() || (item.topic != null && item.topic!!.id > 0L)) {
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.moduleTag.isNotBlank()) {
                Text(
                    text = item.moduleTag,
                    color = tokens.brandText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(Capsule())
                        .background(tokens.brandText.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            item.topic?.takeIf { it.id > 0L && it.name.isNotBlank() }?.let { topic ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .heightIn(min = 28.dp)
                        .clip(Capsule())
                        .background(tokens.brandText.copy(alpha = 0.10f))
                        .clickable { navigateToTopic(context, topic.id, topic.name) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("#", color = tokens.brandText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(2.dp))
                    Text(topic.name, color = tokens.brandText, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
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
                text = item.text.trimEnd(),
                mentions = item.mentions,
                extraEmotes = item.emotes,
                topicLinks = item.topicLinks,
            ),
            onMentionClick = { mid -> if (mid > 0) navigateToSpace(context, mid) },
            onTopicClick = { id, name -> if (id > 0L) navigateToTopic(context, id, name) },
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
