package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.bdfun.navigateToSpace
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.icons.AppGlyph
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun gridVideoOwnerRowMinHeightDp(textScale: Float, fontScale: Float): Float {
    val scaledLineHeightDp = 15f * textScale.coerceAtLeast(0.5f) * fontScale.coerceAtLeast(0.5f)
    return maxOf(28f, scaledLineHeightDp + 6f)
}

@Composable
internal fun GridVideoContent(
    video: VideoItem,
    showOwner: Boolean,
    showPublishDate: Boolean = false,
    onMoreClick: (() -> Unit)? = null,
    moreMorphState: com.aritxonly.teakui.navigation.TeakMorphMenuState? = null,
    onMoreMorphTrigger: (() -> Unit)? = null,
    undoOnly: Boolean = false,
    onUndo: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val gridStyle = LocalGridCardStyle.current
    val undoAlpha = rememberLazyCardFade(undoOnly, 240)
    val showUndo by remember(undoOnly, undoAlpha) {
        derivedStateOf { undoOnly || undoAlpha.value > 0f }
    }

    val density = LocalDensity.current
    val ownerHeight = gridVideoOwnerRowMinHeightDp(gridStyle.textScale, density.fontScale).dp
    Column(modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)) {
        Box(Modifier.fillMaxWidth()) {
            // 撤销态保留整块正常文字（透明）占位，卡片高度和正常态逐像素一致，
            // 不会因为 UP 行被替换成固定高度而缩卡。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = 1f - undoAlpha.value }
                    // 透明占位不参与无障碍语义，读屏只会读到上面的“撤销”。
                    .then(if (undoOnly) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                Text(
                    text = video.title,
                    color = colors.onBackground,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontSize = 13.5.sp * gridStyle.textScale, lineHeight = 18.5.sp * gridStyle.textScale,
                        letterSpacing = (-0.15).sp, fontWeight = FontWeight.Medium,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
                )

                if (showPublishDate && video.pubdate > 0L) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = com.aritxonly.bdfun.core.common.formatDate(video.pubdate),
                        color = colors.onBackgroundVariant,
                        maxLines = 1,
                        style = TextStyle(
                            fontSize = 11.sp * gridStyle.textScale,
                            lineHeight = 14.5.sp * gridStyle.textScale,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
                if (showOwner) {
                    Spacer(Modifier.height(4.dp))
                    GridVideoOwnerRow(video, onMoreClick, moreMorphState, onMoreMorphTrigger, ownerHeight)
                }
            }
            // 淡出结束前保留撤销层；只有撤销态才接管点击。
            if (showUndo) GridVideoUndoOverlay(undoAlpha.value, undoOnly, onUndo, colors)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.GridVideoUndoOverlay(
    alpha: Float,
    undoOnly: Boolean,
    onUndo: (() -> Unit)?,
    colors: top.yukonga.miuix.kmp.theme.Colors,
) {
    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer { this.alpha = alpha }
            .then(
                if (undoOnly) {
                    Modifier.clickable(interactionSource = null, indication = null) { onUndo?.invoke() }
                } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppGlyph(teakIcons.Undo, tint = colors.primary, size = 15.dp)
            Spacer(Modifier.width(4.dp))
            Text(
                text = "撤销",
                color = colors.primary,
                maxLines = 1,
                style = TextStyle(fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
            )
        }
    }
}

@Composable
private fun GridVideoOwnerRow(
    video: VideoItem,
    onMoreClick: (() -> Unit)?,
    moreMorphState: com.aritxonly.teakui.navigation.TeakMorphMenuState?,
    onMoreMorphTrigger: (() -> Unit)?,
    height: androidx.compose.ui.unit.Dp,
) {
    val colors = MiuixTheme.colorScheme
    val gridStyle = LocalGridCardStyle.current
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 播放量/弹幕已上移至封面底部渐变层，这里留给 UP 标识与作者名，避免大字号挤压截断。
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(Capsule())
                    .clickable(interactionSource = null, indication = null) {
                        navigateToSpace(context, video.ownerMid)
                    }
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VideoOwnerBadges(video)
                val metaStyle = TextStyle(
                    fontSize = 11.5.sp * gridStyle.textScale,
                    lineHeight = 15.sp * gridStyle.textScale,
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                )
                Text(
                    text = video.ownerName,
                    color = colors.onBackgroundVariant,
                    style = metaStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        if (onMoreClick != null || moreMorphState != null) {
            Spacer(Modifier.width(4.dp))
            VideoCardMoreButton(
                onClick = onMoreClick ?: {},
                touchWidth = 32.dp,
                touchHeight = 28.dp,
                iconSize = 15.dp,
                tintAlpha = 0.82f,
                morphState = moreMorphState,
                onMorphTrigger = onMoreMorphTrigger,
            )
        }
    }
}
