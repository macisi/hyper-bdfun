package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedAuthorRow(name: String, face: String, selected: Boolean, updated: Boolean,
    live: Boolean = false, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val rowBg = if (selected) colors.surfaceContainer else colors.background
    Row(Modifier.fillMaxWidth().clip(ContinuousCornerShape(14.dp))
        .background(if (selected) colors.surfaceContainer else Color.Transparent)
        .clickable(onClick = onClick).padding(8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(38.dp).semantics { stateDescription = if (updated) "有更新" else if (live) "直播中" else "" }) {
            if (face.isBlank()) {
                val accent = colors.primary
                val accentDeep = colors.primaryVariant
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(accent.copy(alpha = 0.72f), accent, accentDeep),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AppGlyph(teakIcons.All, colors.onPrimary, size = 18.dp)
                }
            } else AsyncImage(model = rememberImageRequest(face), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
            if (updated || live) {
                FeedAvatarUpdateDot(rowBg)
            }
        }
        Text(name, color = if (selected) colors.primary else colors.onBackground, fontSize = 12.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}
