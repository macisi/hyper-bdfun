package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.bdfun.design.BdFunPalette
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue


@Composable
internal fun BoxScope.FullscreenChromeStatus(
    appearance: FullscreenAppearance,
    portrait: Boolean = false,
    deviceStatus: @Composable () -> FullscreenDeviceStatus = { FullscreenDeviceStatus() },
) {
    val edge = if (portrait) 14.dp else 42.dp
    // 横屏时间居中；竖屏没有系统状态栏，把时间放到左上角并给挖孔/前摄留出高度。
    val timeTopInset = if (portrait) {
        val status = androidx.compose.foundation.layout.WindowInsets.statusBars
            .asPaddingValues().calculateTopPadding()
        val cutout = androidx.compose.foundation.layout.WindowInsets.displayCutout
            .asPaddingValues().calculateTopPadding()
        maxOf(status, cutout, 30.dp)
    } else 0.dp
    if (appearance.showTime) {
        FullscreenStatusLine(
            modifier = Modifier
                .align(if (portrait) Alignment.TopStart else Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = if (portrait) 22.dp else edge, top = if (portrait) 6.dp else timeTopInset),
            alignStart = portrait,
        )
    }
    // 网络/电量缩在右上角，和时钟同一行；竖屏时钟在左上，它仍贴右上，不与互动按钮抢行。
    FullscreenDeviceStatusBadge(
        status = deviceStatus(),
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(end = if (portrait) 32.dp else 52.dp, top = if (portrait) 6.dp else timeTopInset),
    )

}

@Composable
internal fun FullscreenHeader(
    info: FullscreenPlayerInfo, actions: FullscreenActions,
    onPanelChanged: (FullscreenPanel) -> Unit, appearance: FullscreenAppearance,
    portrait: Boolean = false, danmakuEnabled: Boolean = true,
) {
    if (portrait) {
        FullscreenHeaderPortrait(info, actions, onPanelChanged, appearance, danmakuEnabled)
        return
    }
    val openStack = LocalOpenVideoStack.current
    // 顶部操作行：返回 / 标题 / 点赞 / 评论 / 收藏 / 分享 / 更多
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 36.dp, end = 24.dp, top = 20.dp)
            .height(46.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .combinedClickable(
                    interactionSource = null, indication = null,
                    onClick = actions.onBack, onLongClick = openStack,
                ),
            contentAlignment = Alignment.Center,
        ) {
            BackChevron()
        }
        Spacer(Modifier.width(3.dp))
        Text(
            text = info.title,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        FullscreenHeaderActions(info, actions, onPanelChanged, appearance)
    }

}

/** 竖屏全屏：标题单独一行，互动与弹幕开关放下一行，顶部避开前摄。 */
@Composable
private fun FullscreenHeaderPortrait(
    info: FullscreenPlayerInfo, actions: FullscreenActions,
    onPanelChanged: (FullscreenPanel) -> Unit, appearance: FullscreenAppearance,
    danmakuEnabled: Boolean,
) {
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val cutout = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(status, cutout, 30.dp)
    // 时间留在状态栏区域，标题与互动行紧贴其下，整体尽量上移。
    Column(Modifier.fillMaxWidth().padding(top = topInset + 4.dp, start = 8.dp, end = 10.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape)
                    .clickable(interactionSource = null, indication = null) { actions.onBack() },
                contentAlignment = Alignment.Center,
            ) { BackChevron() }
            Spacer(Modifier.width(4.dp))
            Text(
                text = info.title, color = Color.White, fontSize = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            if (appearance.showViewerCount) {
                Spacer(Modifier.width(8.dp))
                ViewerGlyph()
                Spacer(Modifier.width(4.dp))
                Text(viewerText(info), color = Color.White.copy(alpha = 0.86f), fontSize = 11.sp)
            }
            Spacer(Modifier.weight(1f))
            FullscreenHeaderActions(info, actions, onPanelChanged, appearance)
        }
    }
}

@Composable
internal fun FullscreenHeaderActions(info: FullscreenPlayerInfo, actions: FullscreenActions, onPanelChanged: (FullscreenPanel) -> Unit, appearance: FullscreenAppearance) {
    val tapFeedback = com.aritxonly.teakui.theme.rememberTeakTapFeedback()
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled = com.aritxonly.teakui.theme.LocalHapticsEnabled.current
    val haptics = remember(context, hapticsEnabled, view) {
        VideoActionHaptics(context, hapticsEnabled, view)
    }
    // 「全屏显示互动按钮」只管点赞 / 评论 / 收藏 / 分享这四个互动项。
    // 「更多」是听视频、稍后再看、小窗、投屏的唯一入口，跟着一起被关掉会把这些功能一起锁死（issue #154）。
    if (appearance.showActions) {
        Spacer(Modifier.width(12.dp))
        BadgeStatAction(
            accentColor = appearance.accentColor,
            icon = painterResource(if (info.liked) appearance.icons.likeFilled else appearance.icons.likeOutline),
            count = info.likeCount,
            active = info.liked,
            animatePress = true,
            glyphScale = 0.92f,
            glyphYOffset = (-1).dp,
            yOffset = (-7).dp,
            xOffset = (-7).dp,
            countYOffset = 8.dp,
            onClick = { haptics.like(positive = !info.liked); actions.onLike() },
        )
        Spacer(Modifier.width(16.dp))
        BadgeStatAction(
            accentColor = appearance.accentColor,
            icon = rememberVectorPainter(teakIcons.Reply),
            count = info.replyCount,
            xOffset = (-4).dp,
            countYOffset = 8.dp,
            onClick = { haptics.tap(); actions.onComment() },
        )
        Spacer(Modifier.width(16.dp))
        BadgeStatAction(
            accentColor = appearance.accentColor,
            icon = painterResource(if (info.favorited) teakIcons.drawables.StarFilled else teakIcons.drawables.Star),
            count = info.favoriteCount,
            active = info.favorited,
            xOffset = 0.dp,
            countYOffset = 8.dp,
            onClick = {
                haptics.favorite(positive = !info.favorited)
                onPanelChanged(FullscreenPanel.Favorite)
                actions.onRequestFavorites()
            },
        )
        Spacer(Modifier.width(16.dp))
        BadgeStatAction(
            accentColor = appearance.accentColor,
            icon = rememberVectorPainter(teakIcons.Share),
            count = info.shareCount,
            countYOffset = 8.dp,
            xOffset = 1.dp,
            onClick = { haptics.tap(); actions.onShare() },
        )
        Spacer(Modifier.width(16.dp))
    }
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 40.dp)
            .semantics { contentDescription = "更多" }
            .clickable(interactionSource = null, indication = null) {
                tapFeedback()
                onPanelChanged(FullscreenPanel.More)
            },
        contentAlignment = Alignment.Center,
    ) {
        MoreGlyph()
    }
}

@Composable
internal fun BoxScope.FullscreenAuthor(
    info: FullscreenPlayerInfo, actions: FullscreenActions,
    appearance: FullscreenAppearance, slots: FullscreenChromeSlots, portrait: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    // 观看人数 + UP 头像 / 昵称；竖屏排在两行标题/操作下面。
    Column(
        modifier = Modifier
            .align(if (portrait) Alignment.BottomStart else Alignment.TopStart)
            .padding(start = if (portrait) 14.dp else 50.dp, top = if (portrait) 0.dp else 60.dp, bottom = if (portrait) 158.dp else 0.dp),
    ) {
        if (!portrait) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UpFollowChip(
                    authorFace = info.authorFace,
                    followed = info.followed,
                    avatar = slots.avatar,
                    consistentColors = true,
                    mid = info.authorMid,
                    onAvatarClick = actions.onAuthorClick,
                ) { actions.onOpenSpace() }
                if (appearance.showViewerCount) {
                    val text = viewerText(info)
                    if (text.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ViewerGlyph()
                            Spacer(Modifier.width(4.dp))
                            Text(text = text, color = Color.White.copy(alpha = 0.86f), fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        } else {
            UpFollowChip(
                authorFace = info.authorFace,
                followed = info.followed,
                avatar = slots.avatar,
                consistentColors = true,
                mid = info.authorMid,
                onAvatarClick = actions.onAuthorClick,
            ) { actions.onOpenSpace() }
        }
    }

}

/**
 * 播放器左上角的 UP 头像 + 关注胶囊。互动弹幕里的关注卡片也复用它，
 * 保证两处是完全同款，不各画一套。
 */
@Composable
fun UpFollowChip(
    authorFace: String,
    followed: Boolean,
    avatar: @Composable (String, Modifier) -> Unit,
    consistentColors: Boolean = false,
    mid: Long = 0L,
    onAvatarClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled = com.aritxonly.teakui.theme.LocalHapticsEnabled.current
    val haptics = remember(context, hapticsEnabled, view) { VideoActionHaptics(context, hapticsEnabled, view) }
    val followClick = { if (!followed) haptics.switchToggle() else haptics.tap(); onClick() }
    val longPress = if (mid > 0L) com.aritxonly.bdfun.design.LocalFollowMenu.current?.invoke(mid, followed, followClick) else null
    val bg = if (followed && !consistentColors) colors.surfaceContainerHigh.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.3f)
    val labelColor = if (followed && !consistentColors) colors.onBackgroundVariant else Color.White
    val rowMod = Modifier.height(26.dp).clip(Capsule()).background(bg)
        .let { if (onAvatarClick == null) it.combinedClickable(interactionSource = null, indication = null, onLongClick = longPress, onClick = followClick) else it }
    val avatarClickMod = if (onAvatarClick != null) {
        Modifier.clickable(interactionSource = null, indication = null) { haptics.tap(); onAvatarClick() }
    } else Modifier
    val labelClickMod = if (onAvatarClick != null) {
        Modifier.combinedClickable(interactionSource = null, indication = null, onLongClick = longPress, onClick = followClick)
    } else Modifier
    Row(verticalAlignment = Alignment.CenterVertically, modifier = rowMod) {
        Box(avatarClickMod.fillMaxHeight().padding(start = 2.dp, top = 2.dp, bottom = 2.dp, end = 4.dp), Alignment.Center) {
            avatar(authorFace, Modifier.size(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)))
        }
        Row(labelClickMod.fillMaxHeight().padding(start = 3.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!followed) { AppGlyph(teakIcons.Add, Color.White, size = 11.dp); Spacer(Modifier.width(2.dp)) }
            Text(if (followed) "已关注" else "关注", color = labelColor, fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun BoxScope.FullscreenTimeline(
    playback: FullscreenPlaybackState, actions: FullscreenActions, scrub: FullscreenScrubActions,
    portrait: Boolean = false,
    chapters: List<com.aritxonly.bdfun.core.model.video.VideoChapter> = emptyList(),
    onOpenChapters: () -> Unit = {},
    accentColor: Color = BdFunPalette.brand(BdFunPalette.StyleHyperBlue, dark = true),
    sponsorSegments: List<com.aritxonly.bdfun.core.model.video.SponsorSegment> = emptyList(),
) {
    val edge = if (portrait) 14.dp else 42.dp
    // 进度：时长在上，进度条紧贴在下；竖屏全屏时底部控件整体抬高，进度条再留一点空隙。
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(start = edge, end = edge, bottom = if (portrait) 82.dp else 52.dp)
            .height(if (chapters.isEmpty()) 58.dp else 70.dp),
    ) {
        if (!portrait) Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 10.dp, bottom = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${formatPlayTime(playback.positionMs)}/${formatPlayTime(playback.durationMs)}",
                color = Color.White.copy(alpha = 0.95f), fontSize = 11.5.sp)
            if (chapters.isNotEmpty()) {
                ChapterTitleAction(chapters.chapterAt(playback.positionMs)?.title ?: "章节", onOpenChapters,
                    Modifier.weight(1f, fill = false))
            }
        }
        if (playback.sleepAtMs > System.currentTimeMillis()) {
            val left = (playback.sleepAtMs - System.currentTimeMillis()) / 1000L
            Text(
                text = "定时关闭 ${left / 60}:${"%02d".format(left % 60)}",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        FullscreenSeekBar(
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            bufferedMs = playback.bufferedMs,
            onSeek = actions.onSeek,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 10.dp),
            externalPressed = playback.scrubbing,
            externalLook = playback.seekLook,
            scrub = scrub,
            chapters = chapters,
            accentColor = accentColor,
            sponsorSegments = sponsorSegments,
            heatmap = SeekHeatmapDisplay(playback.heatmap),
        )
    }

}
