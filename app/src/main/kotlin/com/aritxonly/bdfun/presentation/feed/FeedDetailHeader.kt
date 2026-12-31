package com.aritxonly.bdfun

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.feature.feed.application.FeedDetailUiState
import com.aritxonly.bdfun.ui.FeedCard
import com.aritxonly.bdfun.ui.FeedCardActions
import com.aritxonly.bdfun.ui.FeedCardPresentation
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakListDivider
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun LazyListScope.dynamicDetailHeader(
    snapshot: FeedDetailUiState,
    actions: FeedDetailActions,
    onMore: (FeedItem, TeakMorphMenuState) -> Unit,
) {
    val detail = snapshot.detail
    val liked = snapshot.liked
    val likeCount = snapshot.likeCount
    item(key = "detail-big-title", contentType = "detail_title") {
        // 评论列表左右只留 4dp，标题要和其它页面一样落到「16dp 内容边距 + 10dp 标题边距」。
        TeakLargeTitle(title = "动态详情", modifier = Modifier.padding(start = 12.dp))
    }
    item(key = "detail-dynamic", contentType = "detail_dynamic") {
        val moreMenu = remember(detail.id) { TeakMorphMenuState() }
        Column(modifier = Modifier.fillMaxWidth()) {
            FeedCard(
                item = detail.copy(
                    counts = detail.counts.copy(
                        liked = liked,
                        like = likeCount,
                    ),
                ),
                presentation = FeedCardPresentation(
                    liked = liked,
                    expanded = true,
                    animatedOpen = false,
                    showActions = false,
                    following = snapshot.following,
                    followBusy = snapshot.followBusy,
                ),
                actions = FeedCardActions(
                    onOpen = {},
                    onOpenVideo = actions::openVideo,
                    onOpenForwarded = actions::openForwarded,
                    onLike = actions::like,
                    onComment = {},
                    onRepost = {},
                    moreMorphState = moreMenu,
                    onMore = { onMore(detail, moreMenu) },
                    onOriginalMore = onMore,
                    onFollow = actions::follow,
                ),
                flat = true,
            )
            TeakListDivider(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalInset = 12.dp,
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
internal fun FeedDetailTopBarAuthor(
    detail: FeedItem,
    reveal: Float,
    compact: Boolean,
    onOpenSpace: () -> Unit,
) {
    val shown = reveal.coerceIn(0f, 1f)
    if (shown <= 0.001f || detail.name.isBlank()) return
    val colors = MiuixTheme.colorScheme
    val avatarSize = if (compact) 24.dp else 26.dp
    Row(
        modifier = Modifier
            .graphicsLayer {
                alpha = shown
                translationY = (1f - shown) * 6.dp.toPx()
            }
            .clip(CircleShape)
            .clickable(interactionSource = null, indication = null, enabled = detail.mid > 0L, onClick = onOpenSpace)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = rememberImageRequest(detail.face),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(avatarSize)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = detail.name,
            color = if (detail.authorVip) colors.primary else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
