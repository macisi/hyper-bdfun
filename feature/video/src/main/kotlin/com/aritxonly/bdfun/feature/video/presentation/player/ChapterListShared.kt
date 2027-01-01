package com.aritxonly.bdfun.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.LucideIcons
import top.yukonga.miuix.kmp.basic.DropdownDefaults
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup

internal class ChapterListPalette(
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val activeBg: Color,
    val controlBg: Color,
    val pillBg: Color,
    val thumbPlaceholder: Color,
    val menuContainer: Color,
    val menuText: Color,
    val darkOverlay: Boolean,
)

@Composable
internal fun rememberInlineChapterPalette(): ChapterListPalette {
    val colors = MiuixTheme.colorScheme
    return remember(colors) {
        ChapterListPalette(
            primaryText = colors.onBackground,
            secondaryText = colors.onBackgroundVariant,
            accent = colors.primary,
            activeBg = colors.primary.copy(alpha = 0.10f),
            controlBg = colors.surfaceContainerHigh.copy(alpha = 0.6f),
            pillBg = colors.surfaceContainerHigh,
            thumbPlaceholder = colors.surfaceContainerHigh,
            menuContainer = colors.surfaceContainer,
            menuText = colors.onBackground,
            darkOverlay = false,
        )
    }
}

@Composable
internal fun rememberFullscreenChapterPalette(accentColor: Color): ChapterListPalette =
    remember(accentColor) {
        ChapterListPalette(
            primaryText = Color.White,
            secondaryText = Color.White.copy(alpha = 0.55f),
            accent = accentColor,
            activeBg = accentColor.copy(alpha = 0.18f),
            controlBg = Color.White.copy(alpha = 0.06f),
            pillBg = Color.White.copy(alpha = 0.10f),
            thumbPlaceholder = Color.White.copy(alpha = 0.08f),
            menuContainer = Color(0xFF23252A),
            menuText = Color.White,
            darkOverlay = true,
        )
    }

@Composable
internal fun ChapterHeaderActions(
    hasChapters: Boolean,
    palette: ChapterListPalette,
    onLocateCurrent: () -> Unit,
    onJumpFirst: () -> Unit,
    onJumpLast: () -> Unit,
) {
    if (!hasChapters) return
    var menuExpanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .clip(HyperCornerShape(100.dp))
                .background(palette.pillBg)
                .clickable(interactionSource = null, indication = null, onClick = onLocateCurrent)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AppGlyph(LucideIcons.LocateFixedFilled, palette.primaryText, size = 14.dp, contentDescription = null)
            Text("定位当前", color = palette.primaryText, fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        Box {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(interactionSource = null, indication = null) { menuExpanded = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(teakIcons.More, contentDescription = "更多", tint = palette.primaryText, modifier = Modifier.size(16.dp))
            }
            WindowListPopup(
                show = menuExpanded,
                alignment = PopupPositionProvider.Align.TopEnd,
                enableWindowDim = false,
                onDismissRequest = { menuExpanded = false },
            ) {
                val menuColors = DropdownDefaults.dropdownColors(
                    contentColor = palette.menuText,
                    containerColor = palette.menuContainer,
                )
                ListPopupColumn {
                    DropdownImpl(
                        item = DropdownItem(text = "跳到首章"),
                        optionSize = 2,
                        isSelected = false,
                        index = 0,
                        dropdownColors = menuColors,
                        onSelectedIndexChange = { menuExpanded = false; onJumpFirst() },
                    )
                    DropdownImpl(
                        item = DropdownItem(text = "跳到末章"),
                        optionSize = 2,
                        isSelected = false,
                        index = 1,
                        dropdownColors = menuColors,
                        onSelectedIndexChange = { menuExpanded = false; onJumpLast() },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChapterControlBar(
    chapterCount: Int,
    alwaysVisible: Boolean,
    onAlwaysVisibleChanged: (Boolean) -> Unit,
    palette: ChapterListPalette,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(palette.controlBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "章节进度条常显",
                color = palette.primaryText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (chapterCount > 0) "共 $chapterCount 章 · 隐藏控件时保留章节导航" else "隐藏控件时保留章节导航",
                color = palette.secondaryText,
                fontSize = 11.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val checkedTrack = if (palette.darkOverlay) palette.accent else MiuixTheme.colorScheme.primary
        val checkedThumb = if (palette.darkOverlay) {
            com.aritxonly.bdfun.design.contrastOnAccent(checkedTrack)
        } else {
            MiuixTheme.colorScheme.onPrimary
        }
        val uncheckedTrack = if (palette.darkOverlay) {
            Color.White.copy(alpha = 0.16f)
        } else {
            MiuixTheme.colorScheme.onBackground.copy(alpha = 0.16f)
        }
        Switch(
            checked = alwaysVisible,
            onCheckedChange = onAlwaysVisibleChanged,
            colors = SwitchDefaults.switchColors(
                checkedThumbColor = checkedThumb,
                uncheckedThumbColor = Color.White.copy(alpha = 0.92f),
                checkedTrackColor = checkedTrack,
                uncheckedTrackColor = uncheckedTrack,
            ),
            modifier = Modifier.graphicsLayer { scaleX = 0.84f; scaleY = 0.84f },
        )
    }
}

@Composable
internal fun ChapterListContent(
    chapters: List<VideoChapter>,
    positionMs: Long,
    listState: LazyListState,
    palette: ChapterListPalette,
    playing: Boolean,
    fallbackFrame: (@Composable (Long, Modifier) -> Boolean)?,
    contentPadding: PaddingValues,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = chapters.chapterAt(positionMs)
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(chapters, key = { index, chapter -> "$index-${chapter.startMs}" }) { index, chapter ->
            ChapterListRow(
                index = index,
                chapter = chapter,
                selected = chapter == active,
                playing = playing,
                palette = palette,
                fallbackFrame = fallbackFrame,
                onClick = { onSelect(chapter.startMs) },
            )
        }
    }
}

@Composable
private fun ChapterListRow(
    index: Int,
    chapter: VideoChapter,
    selected: Boolean,
    playing: Boolean,
    palette: ChapterListPalette,
    fallbackFrame: (@Composable (Long, Modifier) -> Boolean)?,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var imageFailed by remember(chapter.imageUrl) { mutableStateOf(false) }
    val tryPrimary = !chapter.imageUrl.isNullOrBlank() && !imageFailed
    val thumbModifier = Modifier.width(96.dp).aspectRatio(16f / 9f).clip(HyperCornerShape(8.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(if (selected) palette.activeBg else Color.Transparent)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tryPrimary) {
            Box(thumbModifier.background(palette.thumbPlaceholder)) {
                AsyncImage(
                    model = chapter.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { err ->
                        imageFailed = true
                        logChapterImageFailure(context, index, chapter.imageUrl, err.result.throwable)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
        } else {
            val drewSprite = fallbackFrame?.invoke(chapter.startMs, thumbModifier) == true
            if (drewSprite) {
                Spacer(Modifier.width(12.dp))
            } else {
                ChapterIndexPill(index = index, selected = selected, palette = palette)
                Spacer(Modifier.width(10.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = chapter.title.ifBlank { "第 ${index + 1} 章" },
                color = if (selected) palette.accent else palette.primaryText,
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${formatPlayTime(chapter.startMs)} – ${formatPlayTime(chapter.endMs)}",
                color = palette.secondaryText,
                fontSize = 11.5.sp,
                maxLines = 1,
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            if (palette.darkOverlay) {
                CollectionPulse(palette.accent, playing)
            } else {
                AppGlyph(LucideIcons.CirclePlay, palette.accent, size = 16.dp, contentDescription = "播放中")
            }
        }
    }
}

@Composable
private fun ChapterIndexPill(index: Int, selected: Boolean, palette: ChapterListPalette) {
    Box(
        modifier = Modifier
            .clip(HyperCornerShape(8.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.16f) else palette.pillBg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = String.format(java.util.Locale.US, "%02d", index + 1),
            color = if (selected) palette.accent else palette.secondaryText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private fun logChapterImageFailure(context: Context, index: Int, rawUrl: String?, error: Throwable) {
    val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    if (!debuggable) return
    val host = runCatching { Uri.parse(rawUrl).host }.getOrNull().orEmpty().ifBlank { "unknown" }
    Log.d("CHAPTER_IMG", "chapter thumbnail load failed index=$index host=$host err=${error::class.java.simpleName}")
}
