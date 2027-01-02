package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.theme.LocalTeakContentColors
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoMetadataInteractions(interaction: com.aritxonly.bdfun.feature.video.application.VideoInteractionState, actions: VideoMetadataActions, appearance: VideoMetadataAppearance, slots: VideoMetadataSlots) {
    val colors = MiuixTheme.colorScheme
    val stripShape = HyperCornerShape(18.dp)
    val stripBackground = if (colors.background.luminance() < 0.5f) colors.surfaceContainer else LocalTeakContentColors.current.groupedBackground
    val liked = interaction.liked
    val disliked = interaction.disliked
    val likedCount = interaction.likeCount
    val coined = interaction.coined
    val coinCount = interaction.coinCount
    val favorited = interaction.favorited
    val favoriteCount = interaction.favoriteCount
    val shareCount = interaction.shareCount
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 只裁背景，不裁子节点：点赞长按的水波纹需要画出操作栏边界。
            .background(stripBackground, stripShape)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ActionStat(
            modifier = Modifier.weight(1f),
            label = "点赞",
            value = likedCount,
            kind = ActionKind.ThumbUp,
            icon = painterResource(appearance.icons.like),
            accentColor = appearance.accentColor,
            activity = slots.activity,
            active = liked,
            onClick = { actions.toggleLike() },
            onLongPress = { actions.tripleAction() },
        )
        ActionStat(
            modifier = Modifier.weight(1f),
            label = "不喜欢",
            value = 0,
            kind = ActionKind.ThumbDown,
            icon = painterResource(appearance.icons.dislike),
            accentColor = appearance.accentColor,
            activity = slots.activity,
            active = disliked,
            onClick = { actions.toggleDislike() },
        )
        ActionStat(
            modifier = Modifier.weight(1f),
            label = "投币",
            value = coinCount,
            kind = ActionKind.Coin,
            icon = painterResource(appearance.icons.coin),
            accentColor = appearance.accentColor,
            activity = slots.activity,
            active = coined,
            onClick = { actions.giveCoin() },
        )
        ActionStat(
            modifier = Modifier.weight(1f),
            label = "收藏",
            value = favoriteCount,
            kind = ActionKind.Star,
            icon = painterResource(appearance.icons.favorite),
            accentColor = appearance.accentColor,
            activity = slots.activity,
            active = favorited,
            onClick = { actions.toggleFavorite() },
        )
        ActionStat(
            modifier = Modifier.weight(1f),
            label = "分享",
            value = shareCount,
            kind = ActionKind.Share,
            icon = painterResource(appearance.icons.share),
            accentColor = appearance.accentColor,
            activity = slots.activity,
            active = false,
            onClick = { actions.shareVideo() },
        )
    }
}
