package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

@Composable
internal fun rememberPlayerSurfaceSlots(hdrDanmakuAlphaScale: Float = 1f): PlayerSurfaceSlots {
    val clampedScale = hdrDanmakuAlphaScale.coerceIn(0.15f, 1f)
    return remember(clampedScale) {
        PlayerSurfaceSlots { items, position, playing, speed, modifier, fullscreen, hotPresentation, hit, ownedCid ->
            val layerModifier = if (clampedScale < 0.999f) {
                modifier.graphicsLayer { alpha = clampedScale }
            } else {
                modifier
            }
            DanmakuLayer(
                items = items,
                positionMs = position,
                playing = playing,
                playbackSpeed = speed,
                modifier = layerModifier,
                fullscreen = fullscreen,
                hotPresentation = hotPresentation,
                hit = hit,
                ownedCid = ownedCid,
            )
        }
    }
}
