package com.aritxonly.bdfun

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.feature.feed.application.FeedDetailUiState
import com.aritxonly.bdfun.ui.ContinuousCornerShape
import com.aritxonly.bdfun.ui.DetailActionBar
import com.aritxonly.bdfun.ui.DetailBarAction
import com.aritxonly.bdfun.ui.formatCount
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedDetailActionBar(snapshot: FeedDetailUiState, actions: FeedDetailActions, onComment: () -> Unit) {
    var showRepost by rememberSaveable { mutableStateOf(false) }
    val iconSize = 20.dp
    DetailActionBar {
        DetailBarAction(
            if (snapshot.liked) "取消点赞" else "点赞",
            if (snapshot.likeCount > 0) formatCount(snapshot.likeCount.toLong()) else "赞",
            selected = snapshot.liked,
            icon = { AppGlyph(teakIcons.drawables.like(snapshot.liked), it, size = iconSize - 1.dp) },
            onClick = actions::like,
        )
        DetailBarAction(
            "评论",
            if (snapshot.detail.comment > 0) formatCount(snapshot.detail.comment.toLong()) else "评论",
            icon = { tint -> AppGlyph(teakIcons.Reply, tint, size = iconSize) },
            onClick = onComment,
        )
        val favoriteLabel = if (snapshot.favorited) "已收藏" else "收藏"
        DetailBarAction(
            if (snapshot.favorited) "取消收藏" else "收藏",
            snapshot.favoriteCount?.takeIf { it > 0 }?.let { formatCount(it.toLong()) } ?: favoriteLabel,
            selected = snapshot.favorited,
            enabled = !snapshot.favoriteBusy,
            icon = { AppGlyph(if (snapshot.favorited) teakIcons.drawables.StarFilled else teakIcons.drawables.Star, it, size = iconSize) },
            onClick = actions::favorite,
        )
        DetailBarAction(
            "转发",
            if (snapshot.repostCount > 0) formatCount(snapshot.repostCount.toLong()) else "转发",
            icon = { AppGlyph(teakIcons.Share, it, size = iconSize) },
            onClick = { showRepost = true },
        )
    }
    FeedRepostSheet(showRepost, snapshot.repostBusy, snapshot.detail, onDismiss = { showRepost = false }) { message ->
        actions.repost(message) { showRepost = false }
    }
}

@Composable
private fun FeedRepostSheet(
    show: Boolean,
    busy: Boolean,
    detail: FeedItem,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit,
) {
    val messageState = rememberTextFieldState()
    LaunchedEffect(show) {
        if (!show && messageState.text.isNotEmpty()) {
            messageState.setTextAndPlaceCursorAtEnd("")
        }
    }
    HyperWindowBottomSheet(
        show = show,
        title = "转发动态",
        onDismissRequest = onDismiss,
        allowDismiss = !busy,
        maxBodyHeight = 328.dp,
        endAction = {
            TextButton(
                text = if (busy) "转发中" else "转发",
                onClick = { onSend(messageState.text.toString().trim()) },
                enabled = !busy,
                minHeight = 36.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxWidth().padding(padding).padding(horizontal = 20.dp)) {
            TextField(
                state = messageState,
                modifier = Modifier.fillMaxWidth(),
                label = "说点什么",
                useLabelAsPlaceholder = true,
                enabled = !busy,
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 6),
            )
            Spacer(Modifier.height(10.dp))
            FeedRepostPreviewCard(detail)
        }
    }
}

@Composable
private fun FeedRepostPreviewCard(detail: FeedItem) {
    val colors = MiuixTheme.colorScheme
    val summary = detail.text
        .ifBlank { detail.title }
        .ifBlank { detail.video?.title.orEmpty() }
        .ifBlank { detail.pgcTitle }
        .ifBlank { "动态内容" }
    val thumb = detail.images.firstOrNull()
        ?: detail.video?.cover?.takeIf { it.isNotBlank() }
        ?: detail.pgcCover.takeIf { it.isNotBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousCornerShape(12.dp))
            .background(colors.surfaceContainerHigh)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = rememberImageRequest(detail.face),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainer),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "@${detail.name}",
                    color = colors.onBackground,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = summary,
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (thumb != null) {
            Spacer(Modifier.width(10.dp))
            AsyncImage(
                model = rememberImageRequest(thumb),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(ContinuousCornerShape(8.dp))
                    .background(colors.surfaceContainer),
            )
        }
    }
}
