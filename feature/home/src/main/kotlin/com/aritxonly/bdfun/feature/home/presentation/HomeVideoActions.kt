package com.aritxonly.bdfun.feature.home.presentation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.formatDate
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Blocklist
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.icon.symbol.Report
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 省略号 / 长按共用的形变菜单宿主。挂在主壳玻璃采样树之外（MainHomeChrome），
 * 否则玻璃会采样到包含自己的那一帧，RenderThread 递归直接闪退。
 */
@Composable
fun HomeVideoMorphHost(
    state: HomeFeedState,
    onOpenWeb: (String) -> Unit,
    onSaveCover: ((VideoItem) -> Unit)? = null,
    onMessage: (String) -> Unit,
) {
    var activeState by remember { mutableStateOf<TeakMorphMenuState?>(null) }
    var lastVideo by remember { mutableStateOf<VideoItem?>(null) }
    LaunchedEffect(state.menuState, state.menuVideo) {
        if (state.menuState != null) activeState = state.menuState
        if (state.menuVideo != null) lastVideo = state.menuVideo
    }
    val menuState = activeState ?: return
    val video = state.menuVideo ?: lastVideo
    val scope = rememberCoroutineScope()
    val actions = state.actions
    val observed by actions.state.collectAsState()
    val context = LocalContext.current
    val busy = observed.busy
    val category = if (observed.video?.bvid == video?.bvid) observed.category else video?.categoryName.orEmpty()
    val categoryLoading = observed.video?.bvid == video?.bvid && observed.categoryLoading
    // 菜单打开时把视频交给业务控制器；否则 perform() 拿不到 target，所有项都会静默无响应。
    LaunchedEffect(actions, video) {
        if (video != null) actions.select(video)
    }
    val clearMenu: () -> Unit = {
        state.menuVideo = null
        state.menuState = null
    }
    // 点任意一项都先把面板关掉，再在后台执行动作；只清理本次关闭的菜单实例避免误清刚打开的新菜单。
    val closeThen: (suspend () -> Unit) -> Unit = { after ->
        val closingMenu = menuState
        closingMenu.close()
        scope.launch {
            delay(240)
            try { after() } finally {
                if (state.menuState === closingMenu) clearMenu()
            }
        }
    }
    val perform: (HomeVideoAction) -> Unit = { action ->
        val targetVideo = video
        closeThen {
            when (val result = actions.perform(action, explicitTarget = targetVideo)) {
                is Outcome.Success -> {
                    // 针对当前视频的“不感兴趣”不弹 toast：提示直接显示在模糊封面上，与撤销入口同卡。
                    if (action == HomeVideoAction.HideVideo) {
                        targetVideo?.let { state.markUndo(it, result.value) }
                    } else {
                        onMessage(result.value)
                    }
                }
                is Outcome.Failure -> onMessage(result.error.messageOr("操作失败，请重试"))
                null -> Unit
            }
        }
    }
    TeakMorphMenuHost(
        menuState,
        onDismiss = clearMenu,
        minWidth = 252.dp,
        maxWidth = 312.dp,
        maxHeight = 440.dp,
    ) { _ ->
        val date = observed.publishedAt.takeIf { observed.video?.bvid == video?.bvid && it > 0 }
            ?: video?.pubdate ?: 0L
        HomeVideoMenuContent(
            video = video,
            publishedAt = date,
            category = category,
            categoryLoading = categoryLoading,
            busy = busy,
            context = context,
            perform = perform,
            closeThen = closeThen,
            onOpenWeb = onOpenWeb,
            onSaveCover = onSaveCover,
            onMessage = onMessage,
        )
    }
}

@Composable
private fun HomeVideoMenuContent(
    video: VideoItem?,
    publishedAt: Long,
    category: String,
    categoryLoading: Boolean,
    busy: Boolean,
    context: Context,
    perform: (HomeVideoAction) -> Unit,
    closeThen: (suspend () -> Unit) -> Unit,
    onOpenWeb: (String) -> Unit,
    onSaveCover: ((VideoItem) -> Unit)?,
    onMessage: (String) -> Unit,
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val dangerColor = if (isDark) Color(0xFFFF5C61) else Color(0xFFD93036)
    // GlassPopupColumn 的固有高度探测只统计前 8 个直接子节点；包一层 Column 让全部菜单项与分隔线一次测全，避免出现多余滚动条。
    Column(modifier = Modifier.fillMaxWidth()) {
        HomeMenuMetaHeader(video?.bvid.orEmpty(), homePublishDate(publishedAt)) {
            val bvid = video?.bvid.orEmpty()
            if (bvid.isNotBlank()) {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("BV 号", bvid))
                onMessage("已复制 BV 号")
            }
            closeThen { }
        }
        HomeMenuDivider()
        HomeMorphActionRow(MiuixIcons.Symbol.Playlist, "添加至稍后再看", enabled = !busy) {
            perform(HomeVideoAction.WatchLater)
        }
        if (onSaveCover != null) {
            HomeMorphActionRow(MiuixIcons.Symbol.Image, "保存封面", enabled = !busy && !video?.cover.isNullOrBlank()) {
                closeThen { video?.let(onSaveCover) }
            }
        }
        HomeMenuDivider()
        // 对齐官方 B 站三维度负反馈：常规前景色弱化心理警示感，仅拉黑/举报保留警示红。
        HomeMorphActionRow(MiuixIcons.Symbol.Hide, "不感兴趣：当前视频", enabled = !busy) {
            perform(HomeVideoAction.HideVideo)
        }
        if ((video?.ownerMid ?: 0L) > 0L) {
            HomeMorphActionRow(MiuixIcons.Symbol.Contacts, "不感兴趣：UP 主", enabled = !busy) {
                perform(HomeVideoAction.HideCreator)
            }
        }
        if (category.isNotBlank() || categoryLoading) {
            val label = category.ifBlank { "分区加载中…" }
            HomeMorphActionRow(MiuixIcons.Symbol.Filter, "不感兴趣：$label", enabled = !busy && category.isNotBlank()) {
                perform(HomeVideoAction.HideCategory)
            }
        }
        HomeMenuDivider()
        HomeMorphActionRow(
            icon = MiuixIcons.Symbol.Blocklist,
            text = "拉黑 ${video?.ownerName.orEmpty()}",
            enabled = !busy && (video?.ownerMid ?: 0L) > 0L,
            contentColor = dangerColor,
        ) { perform(HomeVideoAction.BlockCreator) }
        HomeMorphActionRow(
            icon = MiuixIcons.Symbol.Report,
            text = "举报",
            enabled = (video?.aid ?: 0L) > 0L,
            contentColor = dangerColor,
        ) {
            closeThen {
                val aid = video?.aid ?: 0L
                runCatching { onOpenWeb("https://www.bilibili.com/appeal/?avid=$aid") }
                    .onFailure { onMessage("无法打开举报页面") }
            }
        }
    }
}

@Composable
private fun HomeMenuMetaHeader(bvid: String, date: String, onCopy: () -> Unit) {
    val baseColor = MiuixTheme.colorScheme.onSurfaceContainer
    val label = if (bvid.isNotBlank()) "$bvid · $date" else date
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = bvid.isNotBlank(), onClick = onCopy)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            color = baseColor.copy(alpha = 0.62f),
            style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (bvid.isNotBlank()) {
            AppGlyph(MiuixIcons.Symbol.Copy, tint = baseColor.copy(alpha = 0.6f), size = 14.dp)
        }
    }
}

@Composable
private fun HomeMenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.onSurfaceContainer.copy(alpha = 0.11f)),
    )
}

@Composable
private fun HomeMorphActionRow(
    icon: VariableSymbol,
    text: String,
    enabled: Boolean = true,
    contentColor: Color? = null,
    onClick: () -> Unit,
) {
    val baseColor = contentColor ?: MiuixTheme.colorScheme.onSurfaceContainer
    val activeColor = if (enabled) baseColor else baseColor.copy(alpha = 0.42f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppGlyph(icon, tint = activeColor, size = 17.dp)
        Text(
            text = text,
            color = activeColor,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 菜单顶部元信息采用紧凑 YYYY-MM-DD，避免与 BV 号并排时被截断。 */
private fun homePublishDate(seconds: Long): String {
    if (seconds <= 0L) return "未知"
    return runCatching {
        val date = java.time.Instant.ofEpochSecond(seconds)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
        date.toString()
    }.getOrDefault(runCatching { formatDate(seconds) }.getOrDefault("未知"))
}

