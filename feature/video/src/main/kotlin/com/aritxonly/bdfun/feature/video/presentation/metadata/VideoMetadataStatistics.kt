package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.bdfun.core.common.formatCount
import com.aritxonly.bdfun.core.common.formatDateTime

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import com.aritxonly.teakui.icons.AppGlyph
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
internal fun VideoMetadataTitle(content: VideoMetadataContent, slots: VideoMetadataSlots) {
    val colors = MiuixTheme.colorScheme
    val detail = content.detail
    val video = content.video
    val plainTitle = detail?.title?.takeIf { it.isNotBlank() } ?: video.title
    val copyTitle = androidx.compose.runtime.rememberUpdatedState { slots.copyText(plainTitle) }
    Text(
        text = plainTitle,
        color = colors.onBackground,
        modifier = Modifier.pointerInput(plainTitle) {
            detectTapGestures(onLongPress = { copyTitle.value() })
        }.semantics { onLongClick("复制标题") { copyTitle.value(); true } },
        fontSize = 17.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Medium,
    )
    if (video.isCharge || detail?.isCharge == true) {
        Text(
            text = "充电",
            color = Color.Black,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            modifier = Modifier.padding(top = 4.dp)
                .background(Color(0xFFFFC107).copy(alpha = 0.92f), HyperCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun VideoMetadataStatistics(content: VideoMetadataContent, slots: VideoMetadataSlots) {
    val colors = MiuixTheme.colorScheme
    val detail = content.detail
    val video = content.video
    val online = if (content.onlineCount > 0 || content.onlineText.isNotBlank()) {
        content.onlineText.ifBlank { formatCount(content.onlineCount) }.trimEnd() + "人"
    } else null
    VideoStatisticsLine(
        detail?.play ?: video.play, detail?.danmaku ?: video.danmaku, detail?.pubdate ?: 0L,
        colors.onBackgroundVariant, online = online,
    ) { play, iconSize -> slots.metric(play, colors.onBackgroundVariant, iconSize) }
}

@Composable
internal fun VideoStatisticsLine(
    views: Long, danmaku: Long, pubdate: Long, tint: Color, modifier: Modifier = Modifier,
    online: String? = null, maxLines: Int = Int.MAX_VALUE, metric: @Composable (Boolean, Dp) -> Unit,
) {
    val iconTextSize = 13.sp
    val iconDp = with(LocalDensity.current) { iconTextSize.toDp() }
    val placeholder = androidx.compose.ui.text.Placeholder(
        iconTextSize, iconTextSize, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter,
    )
    val inlineContent = mapOf(
        "play" to androidx.compose.foundation.text.InlineTextContent(placeholder) {
            metric(true, iconDp)
        },
        "danmaku" to androidx.compose.foundation.text.InlineTextContent(placeholder) {
            metric(false, iconDp)
        },
        "online" to androidx.compose.foundation.text.InlineTextContent(placeholder) {
            AppGlyph(teakIcons.drawables.Users, tint, size = iconDp)
        },
    )
    val text = androidx.compose.ui.text.buildAnnotatedString {
        appendInlineContent("play", "播放")
        append("\u00a0" + formatCount(views))
        append("   ")
        appendInlineContent("danmaku", "弹幕")
        append("\u00a0" + formatCount(danmaku))
        pubdate.takeIf { it > 0 }?.let { append("   " + formatDateTime(it)) }
        if (online != null) {
            append("   ")
            appendInlineContent("online", "在看")
            append("\u00a0" + online)
        }
    }
    Text(
        text = text,
        inlineContent = inlineContent,
        color = tint,
        modifier = modifier,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        maxLines = maxLines,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
}
