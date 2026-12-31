package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class VideoGridMetadata { Owner, Date, None }

@Composable
internal fun VideoGridCard(
    video: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 已看进度 0..1（历史记录用），默认不显示 */
    progress: Float = 0f,
    /** 批量管理：右上角勾选圈与选中态。 */
    selection: VideoCardSelection = VideoCardSelection(),
    /** 历史页：统计行先占位，避免补数据时整行突然出现 */
    reserveMeta: Boolean = false,
    /** 个人主页等场景不需要最下面的 UP 行。 */
    metadata: VideoGridMetadata = VideoGridMetadata.Owner,
    onLongClick: (() -> Unit)? = null,
    /** 长按/省略号共用：传入卡片窗口坐标，下拉菜单据此定位。 */
    onLongPressRect: ((Rect) -> Unit)? = null,
    onMoreClick: ((Rect) -> Unit)? = null,
    more: VideoCardMorph? = null,
    /** 「不感兴趣」撤销态：模糊、只留撤销入口、提示文案。 */
    undo: VideoCardUndo = VideoCardUndo(),
) {
    val colors = MiuixTheme.colorScheme
    val haptics = rememberTeakHaptics()
    val bounds = remember { CardBoundsHolder() }
    // 长按起点只在指针事件和长按回调里读写，用普通字段，避免滚动时写快照状态。
    val press = remember { CardPressPoint() }
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource, pressedScale = 0.972f, enabled = !undo.undoOnly)
    // 页面没有显式接线时使用本地形变菜单（空间等直接复用这张卡片的页面）。
    val localMorph = LocalVideoCardMorphMenu.current.takeUnless { video.recommendationEpisodeId > 0L }
    val morphState = more?.state ?: if (localMorph != null) remember(video.bvid) { TeakMorphMenuState() } else null
    val morphTrigger = more?.onTrigger ?: if (localMorph != null && morphState != null) {
        { localMorph.show(video, morphState, null) }
    } else null
    val pointState = if (localMorph != null && more?.state == null) remember(video.bvid) { TeakMorphMenuState() } else null
    val longPressRect = onLongPressRect ?: if (localMorph != null && pointState != null) {
        { rect -> localMorph.show(video, pointState, Offset(rect.left, rect.top)) }
    } else null
    val cardBorder = rememberFeedCardHairline()

    Box(modifier = modifier.reuseMediaCardLayer().onGloballyPositioned { bounds.attach(it) }) {
        Column(
            modifier = Modifier
                .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                .clip(FeedCardShape)
                .background(colors.surfaceContainer)
                .border(0.5.dp, cardBorder, FeedCardShape)
                .trackCardPressPoint(press)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                    onLongClick = { haptics.longPress(); dispatchCardLongClick(bounds, press, longPressRect, onLongClick) },
                ),
        ) {
            GridVideoCover(video, progress, selection.enabled, selection.selected, reserveMeta, undo.blurred, undo.undoMessage)
            GridVideoContent(
                video, metadata == VideoGridMetadata.Owner, metadata == VideoGridMetadata.Date,
                onMoreClick = onMoreClick?.let { moreCb -> { moreCb(bounds.value) } },
                moreMorphState = morphState, onMoreMorphTrigger = morphTrigger,
                undoOnly = undo.undoOnly, onUndo = undo.onUndo,
            )
        }
    }
}

internal fun Modifier.trackCardPressPoint(press: CardPressPoint): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.firstOrNull { it.pressed }?.let { press.value = it.position }
        }
    }
}

internal fun dispatchCardLongClick(
    bounds: CardBoundsHolder,
    press: CardPressPoint,
    longPressRect: ((Rect) -> Unit)?,
    onLongClick: (() -> Unit)?,
) {
    if (longPressRect != null) {
        val b = bounds.value
        val p = Offset(b.left + press.value.x, b.top + press.value.y)
        longPressRect(Rect(p.x, p.y, p.x, p.y))
    } else {
        onLongClick?.invoke()
    }
}


