package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.displayTitle
import com.aritxonly.bdfun.core.domain.isBgmTag
import com.aritxonly.bdfun.core.domain.isTopicTag
import com.aritxonly.bdfun.core.model.video.VideoTag
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.LocalTeakContentColors
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.MusicNote
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 互动栏下方的「发现音乐 / #话题」横向胶囊条，对齐官方 B 站视频详情页入口位置。
 * 调用方通过 `partition` 传入已筛选的可交互 bgm / topic 标签。
 */
@Composable
internal fun VideoDiscoveryTagStrip(
    tags: List<VideoTag>,
    onTagClick: (VideoTag) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tags.isEmpty()) return
    val colors = MiuixTheme.colorScheme
    val pillBg = if (colors.background.luminance() < 0.5f) colors.surfaceContainer
    else LocalTeakContentColors.current.groupedBackground
    val tapFeedback = rememberTeakTapFeedback()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tags.forEach { tag ->
            VideoDiscoveryTagPill(
                tag = tag,
                background = pillBg,
                onClick = {
                    tapFeedback()
                    onTagClick(tag)
                },
            )
        }
    }
}

@Composable
private fun VideoDiscoveryTagPill(
    tag: VideoTag,
    background: Color,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val isBgm = tag.isBgmTag()
    val title = tag.displayTitle()
    val accessibilityLabel = if (isBgm) "发现音乐 $title" else "话题 $title"
    Row(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .widthIn(max = 220.dp)
            .clip(Capsule())
            .background(background)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = accessibilityLabel
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isBgm) {
            AppGlyph(MiuixIcons.Symbol.MusicNote, tint = colors.onBackgroundVariant, size = 14.dp)
            Spacer(Modifier.width(4.dp))
        } else if (tag.isTopicTag()) {
            Text(
                text = "#",
                color = colors.onBackgroundVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = title,
            color = colors.onBackground,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(2.dp))
        AppGlyph(MiuixIcons.Symbol.ChevronForward, tint = colors.onBackgroundVariant, size = 12.dp)
    }
}
