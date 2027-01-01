package com.aritxonly.bdfun.ui

import android.view.Gravity
import android.view.WindowManager
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.aritxonly.bdfun.core.domain.danmakuTimestampMs
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.design.ApplyHyperDialogWindowBlur
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.bdfun.design.findHostActivity
import com.aritxonly.bdfun.design.rememberHyperModalBlurActive
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.icons.AppGlyph
import kotlin.math.roundToInt

@Composable
internal fun DanmakuActionPopup(
    position: Offset, liked: Boolean, count: Long, item: DanmakuItem, onDismiss: () -> Unit,
    onLike: () -> Unit, onCopy: () -> Unit, onReport: (() -> Unit)?, onMore: (DanmakuMenuAction) -> Unit,
) {
    val likeLabel = if (liked) "取消点赞" else "点赞弹幕"
    var expanded by remember(item.id, position) { mutableStateOf(false) }
    var moreAnchor by remember(position) { mutableStateOf<Rect?>(null) }
    val blurCandidate = rememberHyperModalBlurActive()
    val pillTint = Color.Black.copy(alpha = if (blurCandidate) 0.56f else 0.72f).toArgb()
    val containerPx = LocalWindowInfo.current.containerSize
    val hostWindow = LocalContext.current.findHostActivity()?.window

    Dialog(
        onDismissRequest = { if (!expanded) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = true,
            dismissOnBackPress = true,
        ),
    ) {
        var pillSize by remember { mutableStateOf(IntSize.Zero) }
        val blurActive = ApplyHyperDialogWindowBlur(
            backgroundBlurRadius = 20.dp,
            blurBehindRadius = 0.dp,
            cornerRadius = 999.dp,
            windowTintArgb = pillTint,
            dimAmount = 0f,
        )
        val view = LocalView.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        BindDanmakuPopupWindowPlacement(dialogWindow, hostWindow, containerPx, pillSize, position)
        Row(
            Modifier
                .onSizeChanged { pillSize = it }
                .danmakuPopupSurface(CircleShape, blurActive)
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DanmakuCapsuleButton("$likeLabel，$count 个赞", onLike) {
                val accent = danmakuOverlayAccent()
                val tint = if (liked) accent else Color.White
                DanmakuLikeGlyph(liked, tint, outlineInset = 0.25.dp)
                if (count > 0) Text(count.toString(), color = tint, fontSize = 10.sp)
            }
            DanmakuCapsuleButton("复制弹幕", onCopy) { AppGlyph(teakIcons.Copy, Color.White, size = 15.dp) }
            onReport?.let {
                DanmakuCapsuleButton("举报弹幕", it) { AppGlyph(teakIcons.Report, Color.White, size = 15.dp) }
            }
            DanmakuCapsuleButton("更多弹幕操作", { if (moreAnchor != null) expanded = true },
                modifier = Modifier.onGloballyPositioned { coordinates ->
                    val screen = coordinates.positionOnScreen()
                    if (screen.isSpecified) {
                        val hostLoc = IntArray(2)
                        hostWindow?.decorView?.getLocationOnScreen(hostLoc)
                        val inHost = Offset(screen.x - hostLoc[0], screen.y - hostLoc[1])
                        moreAnchor = Rect(inHost, Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat()))
                    }
                }) {
                AppGlyph(teakIcons.More, Color.White, size = 15.dp)
            }
        }
    }
    DanmakuMoreDropdown(item, expanded, moreAnchor, onDismiss = { expanded = false }, onMore)
}

@Composable
private fun DanmakuCapsuleButton(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.widthIn(min = 30.dp).height(30.dp)
            .semantics { contentDescription = label }.clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun DanmakuMoreDropdown(
    item: DanmakuItem, visible: Boolean, anchor: Rect?, onDismiss: () -> Unit, onSelect: (DanmakuMenuAction) -> Unit,
) {
    if (anchor == null) return
    val actions = remember(item) {
        buildList {
            add(DanmakuMenuAction.Seek)
            if (danmakuTimestampMs(item.text, Long.MAX_VALUE) != null) add(DanmakuMenuAction.Timestamp)
            add(DanmakuMenuAction.FollowSend)
            if (item.self) add(DanmakuMenuAction.Recall)
            else if (item.userHash.isNotBlank()) add(DanmakuMenuAction.Block)
        }
    }
    TeakGlassMenu(visible = visible, onDismiss = onDismiss, anchorInWindow = anchor,
        minWidth = 152.dp, maxWidth = 180.dp) {
        actions.forEach { action ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                val icon = when (action) {
                    DanmakuMenuAction.Seek -> teakIcons.Play
                    DanmakuMenuAction.Timestamp -> teakIcons.Link
                    DanmakuMenuAction.Recall -> teakIcons.Undo
                    DanmakuMenuAction.Block -> teakIcons.Blocklist
                    DanmakuMenuAction.FollowSend -> teakIcons.Send
                }
                com.aritxonly.teakui.TeakMenuItem(action.title, onClick = { onDismiss(); onSelect(action) })
                Box(Modifier.padding(end = 16.dp)) {
                    AppGlyph(icon, top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onBackgroundVariant, size = 16.dp)
                }
            }
        }
    }
}

private fun Modifier.danmakuPopupSurface(shape: Shape, blurActive: Boolean): Modifier =
    clip(shape)
        .then(if (blurActive) Modifier else Modifier.background(Color.Black.copy(alpha = 0.68f)))
        .border(0.5.dp, Color.White.copy(alpha = 0.22f), shape)

@Composable
private fun BindDanmakuPopupWindowPlacement(
    dialogWindow: android.view.Window?,
    hostWindow: android.view.Window?,
    containerPx: IntSize,
    pillSize: IntSize,
    position: Offset,
) {
    LaunchedEffect(dialogWindow) {
        dialogWindow?.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
    }
    LaunchedEffect(dialogWindow, hostWindow, containerPx, pillSize, position) {
        val win = dialogWindow ?: return@LaunchedEffect
        val maxX = (containerPx.width - pillSize.width).coerceAtLeast(0)
        val maxY = (containerPx.height - pillSize.height).coerceAtLeast(0)
        val below = position.y.roundToInt()
        val y = (if (below <= maxY) below else below - pillSize.height).coerceIn(0, maxY)
        val x = (position.x.roundToInt() - pillSize.width / 2).coerceIn(0, maxX)
        val hostLoc = IntArray(2)
        hostWindow?.decorView?.getLocationOnScreen(hostLoc)
        val lp = win.attributes
        val targetGravity = Gravity.TOP or Gravity.START
        val targetX = hostLoc[0] + x
        val targetY = hostLoc[1] + y
        val targetAlpha = if (pillSize != IntSize.Zero) 1f else 0f
        val targetFlags = lp.flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (lp.gravity != targetGravity || lp.x != targetX || lp.y != targetY ||
            lp.alpha != targetAlpha || lp.flags != targetFlags
        ) {
            lp.gravity = targetGravity
            lp.x = targetX
            lp.y = targetY
            lp.alpha = targetAlpha
            lp.flags = targetFlags
            win.attributes = lp
        }
    }
}
