package com.aritxonly.bdfun.ui

import androidx.compose.ui.unit.Dp

internal data class CommentThreadViewport(
    val focusRpid: Long, val minTopPx: Float, val playerBottomDp: Dp?, val paneWidth: Dp?,
    val centerContentWidth: Boolean = false,
)
internal class CommentThreadNavigation(
    val onToggleSort: () -> Unit, val onLoadMore: () -> Unit, val onDismiss: () -> Unit,
)
