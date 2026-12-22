package com.aritxonly.bdfun.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.core.model.live.LiveChatKind
import com.aritxonly.bdfun.core.model.live.LiveChatMessage
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.HyperWindowDialog
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal class LiveSessionMuteStateHolder {
    var mutedUsers by mutableStateOf<Set<String>>(emptySet())
        private set
    var mutedKeywords by mutableStateOf<Set<String>>(emptySet())
        private set

    val count: Int
        get() = mutedUsers.size + mutedKeywords.size

    fun muteUser(uname: String) {
        val trimmed = uname.trim()
        if (trimmed.isNotEmpty()) mutedUsers = mutedUsers + trimmed
    }

    fun muteKeyword(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isNotEmpty()) mutedKeywords = mutedKeywords + trimmed
    }

    fun clearAll() {
        mutedUsers = emptySet()
        mutedKeywords = emptySet()
    }

    fun isMuted(message: LiveChatMessage): Boolean {
        if (message.statusEvent != null) return false
        if (message.uname.isNotBlank() && message.uname in mutedUsers) return true
        return mutedKeywords.any { key ->
            message.text.contains(key, ignoreCase = true) ||
                message.uname.contains(key, ignoreCase = true)
        }
    }
}

internal fun filterVisibleLiveMessages(
    messages: List<LiveChatMessage>,
    blockEnter: Boolean,
    blockGift: Boolean,
    mute: LiveSessionMuteStateHolder? = null,
): List<LiveChatMessage> = messages.filter { message ->
    val blockedEnter = blockEnter && message.kind == LiveChatKind.SYSTEM && message.statusEvent == null
    val blockedGift = blockGift && message.kind == LiveChatKind.GIFT
    val muted = mute?.isMuted(message) == true
    !blockedEnter && !blockedGift && !muted
}

@Composable
internal fun LiveIdentityBadges(message: LiveChatMessage, anchorUid: Long) {
    if (anchorUid > 0L && message.senderUid == anchorUid) {
        LiveRoleBadge(label = "主播", color = BrandPink)
    }
    if (message.isAdmin) {
        LiveRoleBadge(label = "房管", color = Color(0xFFFFB74D))
    }
}

@Composable
private fun LiveRoleBadge(label: String, color: Color) {
    Box(
        modifier = Modifier
            .padding(end = 4.dp)
            .clip(Capsule())
            .background(color.copy(alpha = 0.2f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun LiveChatUnreadPill(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = if (unreadCount > 0) "${unreadCount} 条新消息 · 回到底部" else "回到底部"
    Row(
        modifier = modifier
            .clip(Capsule())
            .background(Color(0xD91A1C22))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = BrandPink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
internal fun LiveSessionMuteSummaryChip(
    count: Int,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(Capsule())
            .background(Color(0xB3141519))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClear,
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = "已屏蔽 $count 项 · 清除",
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun LiveChatMessageActionDialog(
    show: Boolean,
    message: LiveChatMessage,
    onCopy: () -> Unit,
    onMuteUser: () -> Unit,
    onMuteKeyword: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val keywordState = rememberTextFieldState(message.text.trim().take(16))
    LaunchedEffect(message.id) {
        keywordState.setTextAndPlaceCursorAtEnd(message.text.trim().take(16))
    }
    HyperWindowDialog(
        show = show,
        title = message.uname.ifBlank { "弹幕操作" },
        summary = message.text.takeIf { it.isNotBlank() },
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                text = "复制弹幕内容",
                onClick = onCopy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(),
            )
            if (message.uname.isNotBlank()) {
                TextButton(
                    text = "本次直播屏蔽用户「${message.uname}」",
                    onClick = onMuteUser,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(),
                )
            }
            LiveKeywordMuteSection(
                keywordState = keywordState,
                onMuteKeyword = onMuteKeyword,
            )
        }
    }
}

@Composable
private fun LiveKeywordMuteSection(
    keywordState: TextFieldState,
    onMuteKeyword: (String) -> Unit,
) {
    val keyword = keywordState.text.toString()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.secondaryVariant.copy(alpha = 0.45f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "本次直播屏蔽关键词",
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                state = keywordState,
                label = "输入屏蔽关键词",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                text = "屏蔽",
                onClick = { onMuteKeyword(keyword) },
                enabled = keyword.isNotBlank(),
                colors = ButtonDefaults.textButtonColorsPrimary(),
                minHeight = 40.dp,
            )
        }
    }
}

@Composable
internal fun LiveChatActionHost(
    target: LiveChatMessage?,
    muteState: LiveSessionMuteStateHolder?,
    context: Context,
    onDismiss: () -> Unit,
) {
    var latestTarget by remember { mutableStateOf<LiveChatMessage?>(null) }
    if (target != null) latestTarget = target
    val message = target ?: latestTarget ?: return
    LiveChatMessageActionDialog(
        show = target != null,
        message = message,
        onCopy = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("弹幕内容", message.text))
            context.showToast("已复制弹幕")
            onDismiss()
        },
        onMuteUser = {
            muteState?.muteUser(message.uname)
            context.showToast("已临时屏蔽用户 ${message.uname}")
            onDismiss()
        },
        onMuteKeyword = { keyword ->
            muteState?.muteKeyword(keyword)
            context.showToast("已临时屏蔽关键词")
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}
