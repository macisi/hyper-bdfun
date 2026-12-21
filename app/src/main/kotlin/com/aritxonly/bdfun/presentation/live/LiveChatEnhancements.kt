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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.core.model.live.LiveChatKind
import com.aritxonly.bdfun.core.model.live.LiveChatMessage
import com.kyant.shapes.Capsule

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
    message: LiveChatMessage,
    onCopy: () -> Unit,
    onMuteUser: () -> Unit,
    onMuteKeyword: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var keyword by remember(message.id) { mutableStateOf(message.text.trim().take(16)) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF21B1D24))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = message.uname.ifBlank { "弹幕操作" },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    maxLines = 3,
                )
            }
            LiveDialogActionRow(label = "复制弹幕内容", onClick = onCopy)
            if (message.uname.isNotBlank()) {
                LiveDialogActionRow(
                    label = "本次直播屏蔽用户「${message.uname}」",
                    onClick = onMuteUser,
                )
            }
            LiveKeywordMuteSection(
                keyword = keyword,
                onKeywordChange = { keyword = it },
                onMuteKeyword = onMuteKeyword,
            )
        }
    }
}

@Composable
private fun LiveDialogActionRow(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun LiveKeywordMuteSection(
    keyword: String,
    onKeywordChange: (String) -> Unit,
    onMuteKeyword: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "本次直播屏蔽关键词",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                BasicTextField(
                    value = keyword,
                    onValueChange = onKeywordChange,
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                    cursorBrush = SolidColor(BrandPink),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(Capsule())
                    .background(BrandPink.copy(alpha = if (keyword.isNotBlank()) 0.9f else 0.35f))
                    .clickable(enabled = keyword.isNotBlank(), onClick = { onMuteKeyword(keyword) })
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text("屏蔽", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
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
    val message = target ?: return
    LiveChatMessageActionDialog(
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
