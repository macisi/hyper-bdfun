package com.aritxonly.bdfun.core.domain

data class ManualPlayOverlayState(
    val autoPlayEnabled: Boolean,
    val playing: Boolean,
    val playWhenReady: Boolean,
    val ended: Boolean,
    val buffering: Boolean,
    val overlayBlocked: Boolean,
)

fun shouldShowManualPlayOverlay(state: ManualPlayOverlayState): Boolean =
    !state.autoPlayEnabled &&
        !state.playing &&
        !state.playWhenReady &&
        !state.ended &&
        !state.buffering &&
        !state.overlayBlocked
