package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import top.yukonga.miuix.kmp.basic.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.live.LiveRoomInfo
import com.aritxonly.bdfun.navigateToSpace
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.teakBackIcon
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor

private val chip = Color(0xA336363F)

@Composable
internal fun LiveRoomRender.RoomHeader(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp), minWidth = 38.dp, minHeight = 38.dp) {
                Icon(teakBackIcon(), "返回", Modifier.size(TeakChromeDefaults.currentTopBarIconSize), Color.White)
            }
            Box(Modifier.weight(1f)) {
                AnchorPill(Modifier)
            }
            Spacer(Modifier.width(8.dp))
            AudiencePill()
            TeakMorphMenuAnchor(menuState) { open ->
                IconButton(onClick = open, modifier = Modifier.size(40.dp), minWidth = 40.dp, minHeight = 40.dp) {
                    Icon(teakIcons.More, "更多", Modifier.size(TeakChromeDefaults.currentTopBarIconSize), Color.White)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            PanelChip(LivePanel.Online)
            PanelChip(LivePanel.Daily)
            Spacer(Modifier.weight(1f))
            PanelChip(LivePanel.More)
        }
    }
}

@Composable
private fun LiveRoomRender.PanelChip(panel: LivePanel) {
    Box(Modifier.height(34.dp).clickable { ui.panel = panel }, contentAlignment = Alignment.Center) {
        Row(Modifier.background(chip, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(panel.title, color = Color.White, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
            if (panel == LivePanel.More) Icon(teakBackIcon(), null,
                Modifier.size(14.dp).then(Modifier.graphicsLayer { rotationZ = 180f }), Color.White)
        }
    }
}

@Composable
private fun LiveRoomRender.AnchorPill(modifier: Modifier) {
    val context = LocalContext.current
    Row(modifier.heightIn(min = 40.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(chip)
        .clickable(enabled = room.uid > 0) { navigateToSpace(context, room.uid) }
        .padding(start = 3.dp, end = 5.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        LiveAvatar(room, 33)
        Column(Modifier.weight(1f, fill = false).padding(horizontal = 5.dp)) {
            Text(room.uname.ifBlank { room.title }, color = Color.White, fontSize = 13.sp, lineHeight = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val subtitle = room.likes?.let { "$it 点赞" } ?: room.areaText
            if (subtitle.isNotBlank()) Text(subtitle, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (room.uid > 0) com.aritxonly.bdfun.design.FollowChip(
            mid = room.uid,
            followed = following, surface = Color.White.copy(alpha = .16f),
            accent = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary, secondary = Color.White, onClick = onFollow,
        )
    }
}

@Composable
private fun LiveRoomRender.AudiencePill() {
    val audience = content.audience
    val online = audience?.online.orEmpty().ifBlank { room.onlineText }
    val count = when (LocalConfiguration.current.screenWidthDp) {
        in 0..339 -> 0
        in 340..379 -> 2
        else -> 3
    }
    Row(Modifier.height(40.dp).clickable { ui.panel = LivePanel.Online },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
        audience?.viewers?.take(count)?.forEachIndexed { index, viewer ->
            val color = listOf(Color(0xFFFFDC83), Color(0xFFD9DCEB), Color(0xFFEAB38E))[index]
            Box(Modifier.size(31.dp)) {
                AsyncImage(viewer.face, viewer.name, Modifier.fillMaxSize().clip(CircleShape)
                    .background(chip).border(1.dp, color, CircleShape))
                Text(viewer.rank.toString(), Modifier.align(Alignment.BottomCenter).offset(y = 2.dp)
                    .background(color, CircleShape).padding(horizontal = 3.dp), color = Color.Black,
                    fontSize = 8.sp, lineHeight = 10.sp)
            }
        }
        if (online.isNotBlank()) Text(online, Modifier.widthIn(max = 66.dp).background(Color(0xDF303039), CircleShape)
            .padding(horizontal = 11.dp, vertical = 7.dp), color = Color.White, fontSize = 12.sp,
            lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
