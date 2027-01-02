package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.openInAppWebPage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.InlineTextContent
import com.aritxonly.bdfun.core.application.*
import com.aritxonly.bdfun.design.LocalBdFunTokens

@Composable
internal fun EmoteText(content: EmoteTextContent, style: EmoteTextStyle, modifier: Modifier = Modifier,
    decorations: EmoteTextDecorations = EmoteTextDecorations(), onMentionClick: ((Long) -> Unit)? = null,
    /** 评论里的 `13:10` 这类时间点：仅播放器页面提供，点了跳转到对应进度。 */
    onSeek: ((Int) -> Unit)? = null,
    onTopicClick: ((Long, String) -> Unit)? = null,
    onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit = {}) {
    val dependencies = LocalRichTextDependencies.current
    // 动态和独立评论页也会直接渲染正文，不应依赖先打开播放器或表情面板。
    androidx.compose.runtime.LaunchedEffect(dependencies.emotes) { dependencies.emotes.ensure() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val linkColor = LocalBdFunTokens.current.brandText
    val text = content.text
    val videoTokens = remember(text) { videoTextTokens(text) }
    val biliTitles = rememberBiliLinkTitles(videoTokens)
    val map = remember(dependencies.emotes.byText, content.extraEmotes) {
        if (content.extraEmotes.isEmpty()) dependencies.emotes.byText else dependencies.emotes.byText + content.extraEmotes
    }
    val analysis = remember(text, map, content.mentions, onMentionClick != null, onSeek != null) {
        analyzeRichText(text, map, content.mentions, onMentionClick != null,
            timestampClick = onSeek != null, videoTokens = videoTokens)
    }
    if (analysis.plainText(decorations.endGap != androidx.compose.ui.unit.TextUnit.Unspecified || decorations.trailingContent != null || decorations.onPrefixClick != null)) {
        PlainEmoteText(text, style, modifier, decorations.overflow, onTextLayout)
        return
    }
    val inline = remember(map, text, style.fontSize) { mutableMapOf<String, InlineTextContent>() }
    val runtime = RichTextRenderContext(content, style, decorations,
        RichTextActions({ dependencies.openVideo(context, it) }, { openInAppWebPage(context, it) }, onMentionClick, onSeek, onTopicClick),
        linkColor, biliTitles, analysis)
    val annotated = remember(map, text, decorations.endGap, content.prefix, style.prefixColor, style.prefixWeight,
        decorations.prefixBadge != null, decorations.prefixColon, decorations.onPrefixClick != null, style.fontSize, decorations.trailingContent != null,
        analysis.mentionList, style.mentionColor, style.replyTargetMentionColor, style.vipMentionColor,
        content.vipMentions, content.topicLinks, onMentionClick != null, onTopicClick != null, analysis.hasUrl, analysis.hasHashtag, linkColor, biliTitles, onSeek != null) {
        buildRichText(runtime, inline)
    }
    AnnotatedEmoteText(annotated, inline, style, modifier, decorations.overflow, onTextLayout)
}
