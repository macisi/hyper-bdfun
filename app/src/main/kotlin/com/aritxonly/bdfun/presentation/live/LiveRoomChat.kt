package com.aritxonly.bdfun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.live.LiveChatKind
import com.aritxonly.bdfun.core.model.live.LiveChatMessage
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.chrome.BindTeakPageScrollState
import kotlinx.coroutines.launch
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
internal fun LiveChatList(
    messages: List<LiveChatMessage>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    muteState: LiveSessionMuteStateHolder? = null,
    bubbles: Boolean = false,
) {
    if (!enabled) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(text = "弹幕已关闭", color = Color.White.copy(alpha = 0.35f), fontSize = 13.sp)
        }
        return
    }
    val settings = LocalSettingsBindings.current
    val blockEnter = settings.liveBlockEnter
    val blockGift = settings.liveBlockGift
    val mutedUsers = muteState?.mutedUsers ?: emptySet()
    val mutedKeywords = muteState?.mutedKeywords ?: emptySet()
    val visibleMessages = remember(messages, blockEnter, blockGift, mutedUsers, mutedKeywords) {
        filterVisibleLiveMessages(messages, blockEnter, blockGift, muteState)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var followingLatest by remember { mutableStateOf(true) }
    var unreadCount by remember { mutableIntStateOf(0) }
    var lastSeenId by remember { mutableLongStateOf(0L) }
    var actionTarget by remember { mutableStateOf<LiveChatMessage?>(null) }
    BindTeakPageScrollState(listState)
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }.collect { (scrolling, canForward) ->
            if (!scrolling) {
                followingLatest = !canForward
                if (!canForward) unreadCount = 0
            }
        }
    }
    LaunchedEffect(visibleMessages.lastOrNull()?.id, followingLatest) {
        val newestId = visibleMessages.lastOrNull()?.id ?: return@LaunchedEffect
        if (followingLatest) {
            unreadCount = 0
            lastSeenId = newestId
            if (!listState.isScrollInProgress) listState.requestScrollToItem(visibleMessages.lastIndex)
        } else if (newestId != lastSeenId) {
            val delta = visibleMessages.count { it.id > lastSeenId }.coerceAtLeast(1)
            unreadCount = (unreadCount + delta).coerceAtMost(999)
            lastSeenId = newestId
        }
    }
    Box(modifier = modifier) {
        LiveChatMessageListBox(
            visibleMessages = visibleMessages,
            listState = listState,
            muteState = muteState,
            followingLatest = followingLatest,
            unreadCount = unreadCount,
            bubbles = bubbles,
            onMessageLongPress = { message ->
                context.teakTapHaptic()
                actionTarget = message
            },
            onClearMutes = {
                context.teakTapHaptic()
                muteState?.clearAll()
            },
            onJumpToBottom = {
                context.teakTapHaptic()
                followingLatest = true
                unreadCount = 0
                scope.launch { listState.animateScrollToItem(visibleMessages.lastIndex) }
            },
        )
    }
    LiveChatActionHost(actionTarget, muteState, context) { actionTarget = null }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.LiveChatMessageListBox(
    visibleMessages: List<LiveChatMessage>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    muteState: LiveSessionMuteStateHolder?,
    followingLatest: Boolean,
    unreadCount: Int,
    bubbles: Boolean,
    onMessageLongPress: (LiveChatMessage) -> Unit,
    onClearMutes: () -> Unit,
    onJumpToBottom: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = if (bubbles) Modifier.fillMaxSize().liveListEdges(listState, chat = true) else Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 14.dp, end = 14.dp,
            top = if (bubbles) 24.dp else 2.dp,
            bottom = if (bubbles) 24.dp else 6.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(5.dp, if (bubbles) Alignment.Bottom else Alignment.Top),
    ) {
        items(visibleMessages, key = { it.id }, contentType = { "live_chat_row" }) { message ->
            if (bubbles) {
                Box(Modifier.fillMaxWidth(0.87f)) {
                    Box(Modifier.background(Color(0x85333440), RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)) {
                        LiveChatRow(message = message, onLongPress = { onMessageLongPress(message) })
                    }
                }
            } else {
                LiveChatRow(message = message, onLongPress = { onMessageLongPress(message) })
            }
        }
    }
    if (muteState != null && muteState.count > 0) {
        LiveSessionMuteSummaryChip(
            count = muteState.count,
            onClear = onClearMutes,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 12.dp),
        )
    }
    if (!followingLatest && visibleMessages.isNotEmpty()) {
        LiveChatUnreadPill(
            unreadCount = unreadCount,
            onClick = onJumpToBottom,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
    }
}

@Composable
internal fun LiveChatRow(
    message: LiveChatMessage,
    onLongPress: (() -> Unit)? = null,
) {
    when (message.kind) {
        LiveChatKind.SYSTEM -> LiveSystemText(message)
        LiveChatKind.GIFT -> Text(
            text = "${message.uname}：${message.text}",
            color = Color(0xFFFFD36B),
            fontSize = 14.4.sp,
        )
        LiveChatKind.SUPER_CHAT -> LiveSuperChatCard(message)
        LiveChatKind.DANMAKU -> LiveDanmakuChatRow(message, onLongPress)
    }
}

@Composable
private fun LiveSuperChatCard(message: LiveChatMessage) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(10.dp))
            .background(Color(0x33FF6699))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = message.amountText.orEmpty(),
            color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary,
            fontSize = 13.2.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(text = message.uname, color = Color.White.copy(alpha = 0.7f), fontSize = 13.2.sp)
            Text(text = message.text, color = Color.White, fontSize = 14.4.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiveDanmakuChatRow(
    message: LiveChatMessage,
    onLongPress: (() -> Unit)?,
) {
    val rowModifier = if (onLongPress != null) {
        Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = onLongPress)
    } else {
        Modifier.fillMaxWidth()
    }
    // 徽标、昵称、正文和表情放在同一个 AnnotatedString 里，换行后从气泡左边缘对齐，
    // 不会再被 Row 里的徽标挤出半截缩进。
    Box(modifier = rowModifier) { LiveChatRichText(message) }
}

/** 系统提示：只读、弱化的单行文本。 */
@Composable
private fun LiveSystemText(message: LiveChatMessage) {
    Text(
        text = message.text,
        color = Color.White.copy(alpha = 0.45f),
        fontSize = 14.4.sp,
    )
}

/* ------------------------------------------------------------------ */
/* 输入条：和视频页同款的胶囊，但用纯色底（本页不用玻璃）                */
/* ------------------------------------------------------------------ */
