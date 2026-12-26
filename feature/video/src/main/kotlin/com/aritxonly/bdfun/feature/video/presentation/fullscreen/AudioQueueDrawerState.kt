package com.aritxonly.bdfun.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 二级分段控件配色：浅色模式采用微暗凹槽底与纯白抬升滑块，深色模式保持通透微光层级。 */
internal data class AudioSegmentColors(
    val track: Color = Color.White.copy(alpha = 0.08f),
    val active: Color = Color.White.copy(alpha = 0.18f),
    val activeBorder: Color = Color.White.copy(alpha = 0.10f),
    val shadowElevation: Dp = 0.dp,
)

/** 队列与定时浮层配色令牌：全屏使用高对比深底白字，竖屏自适应 Miuix 主题表面色。 */
internal data class AudioOverlayColors(
    val textPrimary: Color = Color.White,
    val textSecondary: Color = Color.White.copy(alpha = 0.64f),
    val textMuted: Color = Color.White.copy(alpha = 0.45f),
    val rowSurface: Color = Color.White.copy(alpha = 0.05f),
    val rowSurfaceElevated: Color = Color.White.copy(alpha = 0.11f),
    val chipSurface: Color = Color.White.copy(alpha = 0.10f),
    val chipBorder: Color = Color.White.copy(alpha = 0.14f),
    val segment: AudioSegmentColors = AudioSegmentColors(),
    val searchSurface: Color = Color.White.copy(alpha = 0.10f),
    val thumbnailPlaceholder: Color = Color.White.copy(alpha = 0.08f),
    val iconNormal: Color = Color.White.copy(alpha = 0.74f),
) {
    val divider: Color get() = textPrimary.copy(alpha = 0.08f)
    val iconDisabled: Color get() = iconNormal.copy(alpha = 0.28f)
}

internal val LocalAudioOverlayColors = compositionLocalOf { AudioOverlayColors() }

@Composable
internal fun audioOverlayColors(fullscreen: Boolean): AudioOverlayColors {
    if (fullscreen) return AudioOverlayColors()
    val colors = MiuixTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val segmentColors = if (isDark) {
        AudioSegmentColors(
            track = Color.White.copy(alpha = 0.07f),
            active = Color.White.copy(alpha = 0.17f),
            activeBorder = Color.White.copy(alpha = 0.10f),
            shadowElevation = 0.dp,
        )
    } else {
        AudioSegmentColors(
            track = Color.Black.copy(alpha = 0.06f),
            active = Color.White,
            activeBorder = Color.Black.copy(alpha = 0.06f),
            shadowElevation = 2.dp,
        )
    }
    return AudioOverlayColors(
        textPrimary = colors.onBackground,
        textSecondary = colors.onBackgroundVariant,
        textMuted = colors.onBackgroundVariant.copy(alpha = 0.76f),
        rowSurface = colors.onBackground.copy(alpha = 0.05f),
        rowSurfaceElevated = colors.onBackground.copy(alpha = 0.09f),
        chipSurface = colors.onBackground.copy(alpha = 0.08f),
        chipBorder = colors.onBackground.copy(alpha = 0.14f),
        segment = segmentColors,
        searchSurface = colors.onBackground.copy(alpha = 0.07f),
        thumbnailPlaceholder = colors.surfaceContainerHigh,
        iconNormal = colors.onBackgroundVariant,
    )
}

/** 听歌播放队列抽屉的状态持有者：管理 Tab、分 P 搜索与收藏夹歌单异步加载。 */
internal class AudioQueueDrawerStateHolder {
    val activeTab = mutableIntStateOf(0)
    val viewingScope = mutableStateOf<com.aritxonly.bdfun.core.domain.ListenEffectiveScope?>(null)
    val searchFieldState = TextFieldState()
    val folders = mutableStateOf<List<FavoriteFolder>>(emptyList())
    val foldersLoading = mutableStateOf(false)
    val foldersLoadedOnce = mutableStateOf(false)
    val foldersError = mutableStateOf<String?>(null)
    val unauthenticated = mutableStateOf(false)
    val launchingFolderId = mutableStateOf<Long?>(null)

    suspend fun ensureFoldersLoaded(
        load: suspend () -> Outcome<List<FavoriteFolder>>,
        force: Boolean = false,
    ) {
        if (foldersLoading.value) return
        if (!force && foldersLoadedOnce.value) return
        foldersLoading.value = true
        foldersError.value = null
        unauthenticated.value = false
        when (val result = load()) {
            is Outcome.Success -> {
                folders.value = result.value
                foldersLoadedOnce.value = true
            }
            is Outcome.Failure -> {
                when (val err = result.error) {
                    AppError.LoginExpired -> unauthenticated.value = true
                    is AppError.Network -> foldersError.value = err.message.ifBlank { "网络异常，请重试" }
                    is AppError.RiskControl -> foldersError.value = err.message.ifBlank { "请求受限，请稍后重试" }
                    else -> foldersError.value = "加载收藏夹失败"
                }
            }
        }
        foldersLoading.value = false
    }

    fun sortedFolders(pinnedIds: Set<Long>): List<FavoriteFolder> {
        val list = folders.value
        if (pinnedIds.isEmpty()) return list
        val pinned = list.filter { it.id in pinnedIds }
        val others = list.filter { it.id !in pinnedIds }
        return pinned + others
    }

    fun filterPages(pages: List<VideoPage>): List<IndexedValue<VideoPage>> {
        val keyword = searchFieldState.text.toString().trim()
        val indexed = pages.withIndex().toList()
        if (keyword.isBlank()) return indexed
        return indexed.filter { (index, page) ->
            val pTag = "P${index + 1}"
            page.part.contains(keyword, ignoreCase = true) ||
                pTag.contains(keyword, ignoreCase = true)
        }
    }
}

/** 队列抽屉与控制器之间的动作打包，避免面板组件参数超过上限。 */
internal class AudioQueueDrawerActions(
    val listen: PlayerListenPorts,
    val onPageSelected: (VideoPage) -> Unit,
    val onOpenVideo: (VideoItem) -> Boolean,
    val onToast: (String) -> Unit,
    val onDismiss: () -> Unit,
    val onReloadDetail: () -> Unit = {},
)
