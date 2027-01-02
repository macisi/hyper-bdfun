package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.navigateToSpace
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.design.contrastOnAccent
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedCardAuthor(
    item: FeedItem,
    live: Boolean = false,
    moreMorphState: com.aritxonly.teakui.navigation.TeakMorphMenuState? = null,
    onMore: (() -> Unit)? = null,
    following: Boolean? = null,
    followBusy: Boolean = false,
    onFollow: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val onOpenSpace = { if (item.mid > 0L) navigateToSpace(context, item.mid) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FeedCardAvatarBadge(item = item, live = live, onOpenSpace = onOpenSpace)
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = if (item.authorVip) colors.primary else colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .offset(y = 2.dp)
                    .clickable(interactionSource = null, indication = null, onClick = onOpenSpace),
            )
            Text(
                text = item.time,
                color = colors.onBackgroundVariant,
                fontSize = 11.sp,
                modifier = Modifier.offset(x = 1.dp),
            )
        }
        if (onFollow != null && following != null) {
            Spacer(Modifier.width(8.dp))
            FeedCardFollowPill(mid = item.mid, following = following, followBusy = followBusy, onFollow = onFollow)
        }
        // 省略号贴卡片最右；横排垂直居中，恰好和左边头像同高。
        if (moreMorphState != null) {
            if (onFollow != null && following != null) Spacer(Modifier.width(8.dp))
            VideoCardMoreButton(
                onClick = onMore ?: {},
                touchSize = 24.dp,
                iconSize = 16.dp,
                morphState = moreMorphState,
                onMorphTrigger = onMore,
            )
        }
    }
}

@Composable
private fun FeedCardAvatarBadge(item: FeedItem, live: Boolean, onOpenSpace: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Box(Modifier.size(34.dp)) {
        AsyncImage(
            model = rememberImageRequest(item.face),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh)
                .clickable(interactionSource = null, indication = null, onClick = onOpenSpace),
        )
        if (live) {
            // 动态卡片里只保留「直播中」胶囊，不再加静态粉圈；圆圈动效只属于顶部头像行。
            val badgeBg = colors.primary
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 2.dp)
                    .clip(Capsule())
                    .background(colors.surfaceContainer)
                    .padding(0.8.dp)
                    .clip(Capsule())
                    .background(badgeBg)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    text = "直播中",
                    color = contrastOnAccent(badgeBg),
                    fontSize = 7.5.sp,
                    lineHeight = 9.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FeedCardFollowPill(mid: Long, following: Boolean, followBusy: Boolean, onFollow: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val longPress = if (mid > 0L) com.aritxonly.bdfun.design.LocalFollowMenu.current?.invoke(mid, following, onFollow) else null
    // 外层补齐 ≥ 32dp 垂直点击热区，内部胶囊保持 26dp 视觉高度。
    Box(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                enabled = !followBusy,
                onLongClick = longPress,
                onLongClickLabel = "关注选项",
                onClick = onFollow,
            )
            .semantics { contentDescription = if (following) "取消关注" else "关注" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(26.dp)
                .clip(Capsule())
                .background(if (following) colors.surfaceContainerHigh else colors.primary)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (following) "已关注" else "+ 关注",
                color = if (following) colors.onBackgroundVariant else colors.onPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}
