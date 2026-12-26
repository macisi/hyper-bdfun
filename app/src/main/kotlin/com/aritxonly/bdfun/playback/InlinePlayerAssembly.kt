package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.BrandPink

internal fun inlinePlayerAppearance() = InlinePlayerAppearance(
    TeakIcon.PlayerPlay, BrandPink, TeakIcon.PlayerNext,
)

@Composable
internal fun InlinePlayerCover(cover: String, modifier: Modifier) {
    AsyncImage(model = rememberImageRequest(cover, size = PLAYER_COVER_CACHE_SIZE), contentDescription = null,
        contentScale = ContentScale.Crop, modifier = modifier)
}
