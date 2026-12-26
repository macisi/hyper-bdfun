package com.aritxonly.bdfun.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.modal.SheetHeight
import top.yukonga.miuix.kmp.basic.Icon

@Composable
internal fun AudioQueueDrawerOverlay(
    visible: Boolean,
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    accentColor: Color,
    coverSlot: @Composable (String, Modifier) -> Unit,
    drawerActions: AudioQueueDrawerActions,
    maxSheetHeight: Dp? = null,
) {
    val drawerState = remember { AudioQueueDrawerStateHolder() }
    val pinnedIds by drawerActions.listen.queue.favorites.pinnedFolderIds.collectAsStateWithLifecycle()
    LaunchedEffect(visible) {
        if (visible) drawerState.viewingScope.value = null
    }
    LaunchedEffect(visible, drawerState.activeTab.intValue) {
        if (visible && drawerState.activeTab.intValue == 2) {
            drawerState.ensureFoldersLoaded(drawerActions.listen.queue.favorites.loadFavoriteFolders)
        }
    }
    val overlayColors = audioOverlayColors(fullscreen = false)
    HyperWindowBottomSheet(
        show = visible,
        title = "播放队列与歌单",
        onDismissRequest = drawerActions.onDismiss,
        sheetHeight = SheetHeight.MEDIUM,
        maxBodyHeight = maxSheetHeight ?: 440.dp,
        startAction = {
            TeakIconButton(onClick = drawerActions.onDismiss) {
                Icon(teakIcons.Close, contentDescription = "关闭")
            }
        },
    ) { padding ->
        CompositionLocalProvider(
            LocalTeakBackdrop provides null,
            LocalAudioOverlayColors provides overlayColors,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 14.dp),
            ) {
                AudioQueueDrawerBody(
                    state = drawerState,
                    info = info,
                    playback = playback,
                    pinnedIds = pinnedIds,
                    accentColor = accentColor,
                    coverSlot = coverSlot,
                    drawerActions = drawerActions,
                )
            }
        }
    }
}

@Composable
internal fun AudioQueuePanel(
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    accentColor: Color,
    coverSlot: @Composable (String, Modifier) -> Unit,
    onPageSelected: (VideoPage) -> Unit,
    onReloadDetail: () -> Unit = {},
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val listenUi = playback.listenUi
    val drawerState = remember { AudioQueueDrawerStateHolder() }
    val pinnedIds by listenUi.listenPorts.queue.favorites.pinnedFolderIds.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { drawerState.viewingScope.value = null }
    LaunchedEffect(drawerState.activeTab.intValue) {
        if (drawerState.activeTab.intValue == 2) {
            drawerState.ensureFoldersLoaded(listenUi.listenPorts.queue.favorites.loadFavoriteFolders)
        }
    }
    val drawerActions = remember(listenUi, onPageSelected, onReloadDetail, onClose, context) {
        AudioQueueDrawerActions(
            listen = listenUi.listenPorts,
            onPageSelected = onPageSelected,
            onOpenVideo = listenUi.onOpenQueueVideo,
            onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
            onDismiss = onClose,
            onReloadDetail = onReloadDetail,
        )
    }
    CompositionLocalProvider(
        LocalTeakBackdrop provides null,
        LocalAudioOverlayColors provides audioOverlayColors(fullscreen = true),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PanelHeader("播放队列", onClose)
            Spacer(Modifier.height(10.dp))
            AudioQueueDrawerBody(
                state = drawerState,
                info = info,
                playback = playback,
                pinnedIds = pinnedIds,
                accentColor = accentColor,
                coverSlot = coverSlot,
                drawerActions = drawerActions,
            )
        }
    }
}

@Composable
private fun AudioQueueDrawerBody(
    state: AudioQueueDrawerStateHolder,
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    pinnedIds: Set<Long>,
    accentColor: Color,
    coverSlot: @Composable (String, Modifier) -> Unit,
    drawerActions: AudioQueueDrawerActions,
) {
    val activeTab = state.activeTab.intValue
    val overlay = LocalAudioOverlayColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("当前队列", "分 P 搜索", "收藏夹歌单").forEachIndexed { index, label ->
                val selected = activeTab == index
                Column(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clickable(interactionSource = null, indication = null) { state.activeTab.intValue = index }
                        .padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) overlay.textPrimary else overlay.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(2.5.dp)
                            .clip(HyperCornerShape(100.dp))
                            .background(if (selected) accentColor else Color.Transparent),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(overlay.divider),
        )
        Spacer(Modifier.height(10.dp))
        when (activeTab) {
            0 -> AudioCurrentQueueTab(state, info, playback, playback.listenUi.queueState, accentColor, coverSlot, drawerActions, Modifier.weight(1f))
            1 -> AudioPartsSearchTab(state, info, playback.playing, accentColor, drawerActions, Modifier.weight(1f))
            else -> AudioFavoritePlaylistsTab(state, pinnedIds, accentColor, coverSlot, drawerActions, Modifier.weight(1f))
        }
    }
}
