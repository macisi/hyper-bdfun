package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperCornerShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoMetadataInteractions(interaction: com.aritxonly.bdfun.feature.video.application.VideoInteractionState, actions: VideoMetadataActions, appearance: VideoMetadataAppearance, slots: VideoMetadataSlots) {
    val colors = MiuixTheme.colorScheme
    val stripShape = HyperCornerShape(18.dp)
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
            .clip(stripShape)
            .background(colors.surfaceContainer)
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
            modifier = Modifier.weight(0.75f).graphicsLayer { alpha = if (disliked) 0.95f else 0.55f },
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
