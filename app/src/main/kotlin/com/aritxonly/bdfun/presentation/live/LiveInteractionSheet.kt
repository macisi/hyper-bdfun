package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.live.*
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.navigateToLiveRoom
import com.aritxonly.bdfun.navigateToSpace
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator

@Composable
internal fun LiveRoomRender.RoomSheet(landscape: Boolean) {
    val active = ui.panel
    var retained by remember { mutableStateOf<LivePanel?>(null) }
    SideEffect { if (active != null) retained = active }
    val panel = active ?: retained ?: return
    val dismiss = { ui.panel = null }
    if (landscape) {
        val reveal = remember { Animatable(0f) }
        LaunchedEffect(active != null) {
            reveal.animateTo(if (active == null) 0f else 1f, tween(220))
            if (ui.panel == null) retained = null
        }
        BackHandler(enabled = active != null, onBack = dismiss)
        LiveSidePanel(panel.title, reveal.value, dismiss) { PanelBody(panel, dismiss) }
        return
    }
    HyperWindowBottomSheet(
        contentFadeHeight = 0.dp,
        show = active != null, title = panel.title, onDismissRequest = dismiss,
        onDismissFinished = { if (ui.panel == null) retained = null },
        startAction = { TeakIconButton(onClick = dismiss) { Icon(teakIcons.Close, "关闭") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                PanelBody(panel, dismiss)
            }
        }
    }
}

/** 横屏设置面板沿用直播左侧的渐变遮罩，避免和全屏播放控件抢层级。 */
@Composable
private fun LiveSidePanel(title: String, reveal: Float, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelWidth = (maxWidth.value * 0.41f).dp.coerceAtLeast(360.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = reveal }
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        0.25f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.25f),
                        0.58f to Color.Black.copy(alpha = 0.74f),
                        0.68f to Color.Black.copy(alpha = 0.95f),
                        1f to Color.Black,
                    ),
                )
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(panelWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    alpha = reveal
                    translationX = (1f - reveal) * size.width
                }
                .clickable(interactionSource = null, indication = null) {}
                .navigationBarsPadding()
                .padding(start = 32.dp, end = 30.dp, top = 30.dp, bottom = 18.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                TeakIconButton(onClick = onDismiss) { Icon(teakIcons.Close, "关闭", tint = Color.White) }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().weight(1f)) { content() }
        }
    }
}

@Composable
private fun LiveRoomRender.PanelBody(panel: LivePanel, dismiss: () -> Unit) {
    key(panel) {
        when (panel) {
            LivePanel.Gifts -> {
                Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                    GiftLink(room.roomId)
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        SheetList(load = { actions.panels.gifts()?.chunked(4) }) { row -> GiftRow(row) }
                    }
                }
            }
            LivePanel.More -> SheetList(load = actions.panels.more) { room ->
                val context = LocalContext.current
                MoreRoomRow(room) {
                    ui.panel = null
                    context.startActivity(
                        com.aritxonly.bdfun.navigation.createRouteIntent(
                            context,
                            com.aritxonly.bdfun.core.navigation.Route.LiveRoom(roomId = room.roomId),
                        ).putExtra(com.aritxonly.bdfun.LiveRoomActivity.EXTRA_FROM_LIVE_PAGE, false),
                    )
                    context.findLiveActivity()?.finish()
                }
            }
            LivePanel.Online, LivePanel.Daily -> SheetList(load = {
                actions.panels.viewers(panel == LivePanel.Daily)?.viewers
            }) { viewer -> ViewerRow(viewer) }
        }
    }
}

@Composable
private fun <T> SheetList(load: suspend () -> List<T>?, row: @Composable (T) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var rows by remember { mutableStateOf<List<T>?>(null) }
    LaunchedEffect(attempt) {
        loading = true
        rows = load()
        loading = false
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            loading -> InfiniteProgressIndicator(color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary, size = 28.dp)
            rows == null -> Text("加载失败，点击重试", Modifier.clickable { attempt++ }.padding(16.dp))
            rows.isNullOrEmpty() -> Text("暂无数据", color = Color.LightGray)
            else -> {
                val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
                LazyColumn(Modifier.fillMaxSize().liveListEdges(scroll), state = scroll) {
                    items(rows.orEmpty()) { row(it) }
                }
            }
        }
    }
}

@Composable
private fun ViewerRow(viewer: LiveViewer) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().clickable(enabled = viewer.uid > 0) { navigateToSpace(context, viewer.uid) }
        .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            viewer.rank.toString(),
            Modifier.width(32.dp),
            color = if (viewer.rank <= 3) top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary else Color.LightGray,
        )
        AsyncImage(viewer.face, null, Modifier.size(36.dp).clip(CircleShape))
        Text(viewer.name, Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(viewer.score, color = Color.LightGray, fontSize = 13.sp)
    }
}

@Composable
private fun GiftLink(roomId: Long) {
    val context = LocalContext.current
    val handler = LocalUriHandler.current
    Text("暂不支持送礼，请前往哔哩哔哩官方客户端操作",
        Modifier.fillMaxWidth().clickable {
            runCatching { handler.openUri("https://live.bilibili.com/$roomId") }
                .onFailure { context.showToast("无法打开直播间") }
        }.padding(vertical = 10.dp), color = Color.LightGray, fontSize = 13.sp,
        textAlign = TextAlign.Center)
}

@Composable
private fun MoreRoomRow(room: LiveCard, onClick: () -> Unit) {
    val coverWidth = 150.dp
    val coverHeight = coverWidth * 9f / 16f
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 7.dp)) {
        AsyncImage(room.cover, null, Modifier.size(coverWidth, coverHeight)
            .clip(com.aritxonly.teakui.teakContainerShape(9.dp)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f).heightIn(min = coverHeight).padding(start = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
            Text(room.title, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (room.watchedText.isNotBlank()) {
                Text(room.watchedText, color = Color.LightGray, fontSize = 12.sp, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnchorBadge()
                Spacer(Modifier.width(4.dp))
                Text(room.uname, color = Color.LightGray, fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun GiftRow(row: List<LiveGift>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        row.forEach { gift ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(gift.image, null, Modifier.size(52.dp))
                Text(gift.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(gift.price, color = Color.LightGray, fontSize = 11.sp)
            }
        }
        if (row.size < 4) Spacer(Modifier.weight((4 - row.size).toFloat()))
    }
}
