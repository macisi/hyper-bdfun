package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.assist.VideoAssistSnapshot

@Composable
internal fun VideoDetailSheets(input: VideoDetailSheetInput) {
    val ui = input.ui
    val content = input.content
    val interaction = content.interaction
    val actions = input.actions
    val page = LocalVideoPageState.current
    val session = page.dependencies.comments.session
    val portraitMode = LocalPortraitMode.current
    val portraitActive = portraitMode?.active == true
    val sheetMaxHeight = rememberVideoSheetMaxHeight(
        playerBottomPx = if (ui.fullscreen.value) 0f else page.playerBottomPx,
        fullscreen = ui.fullscreen.value,
    )
    // 竖屏信息流里 ui.fullscreen.value 本身为 true，发现音乐弹层需与 0.61f 详情面板对齐以免遮挡视频。
    val bgmMaxHeight = if (portraitActive) {
        LocalWindowInfo.current.containerDpSize.height * 0.61f
    } else sheetMaxHeight
    SyncVideoAssistSnapshot(page = page, content = content)
    LaunchedEffect(ui.fullscreen.value, portraitActive, portraitMode?.detailTab) {
        if (ui.fullscreen.value && !portraitActive) {
            ui.aiSummarySheet.value = false
            ui.bgmSheetMusicId.value = null
        } else if (portraitActive && portraitMode?.detailTab == null) {
            ui.bgmSheetMusicId.value = null
        }
    }
    // 首次打开弹层前不创建输入框和收藏夹列表；用过后保留组合，让退场动画正常结束。
    var mounted by remember { mutableStateOf(false) }
    if (!mounted) {
        if (!ui.coinSheet.value && !ui.favSheet.value && !ui.aiSummarySheet.value && ui.bgmSheetMusicId.value == null) return
        androidx.compose.runtime.SideEffect { mounted = true }
    }

    CoinPayOverlay(
        visible = ui.coinSheet.value,
        balance = session.value?.coins,
        alreadyCoined = interaction.coined,
        allowTwoCoins = actions.allowTwoCoins,
        onDismiss = { ui.coinSheet.value = false },
        onConfirm = { count, alsoLike -> actions.doCoin(count, alsoLike) },
    )
    VideoFavoriteSheetHost(ui = ui, interaction = interaction, actions = actions, maxBodyHeight = sheetMaxHeight)
    VideoAiSummarySheetHost(input = input, page = page, maxBodyHeight = sheetMaxHeight)
    MusicDiscoverySheetHost(input = input, page = page, portraitActive = portraitActive, maxBodyHeight = bgmMaxHeight)
}

@Composable
private fun SyncVideoAssistSnapshot(
    page: VideoPagePresentationState,
    content: VideoScreenContent,
) {
    val detail = content.read.detail
    val metadata = content.metadata
    val cid = content.selection.cid.takeIf { it > 0L } ?: detail?.cid ?: content.video.cid
    LaunchedEffect(detail, cid, metadata.chapters, metadata.aiSummary) {
        page.assistSnapshot = detail?.let { currentDetail ->
            VideoAssistSnapshot(
                detail = currentDetail,
                cid = cid,
                positionMs = page.danmakuProgressMs.coerceAtLeast(0L),
                chapters = if (metadata.chapterCid == cid) metadata.chapters else emptyList(),
                aiSummary = metadata.aiSummary?.takeIf { metadata.aiSummaryCid == cid },
            )
        }
    }
}

@Composable
private fun VideoFavoriteSheetHost(
    ui: VideoDetailUiStateHolder,
    interaction: com.aritxonly.bdfun.feature.video.application.VideoInteractionState,
    actions: VideoDetailViewActions,
    maxBodyHeight: Dp,
) {
    var stagedFolders by remember { mutableStateOf<Set<Long>>(emptySet()) }
    LaunchedEffect(ui.favSheet.value) {
        if (ui.favSheet.value) stagedFolders = interaction.folderIds
    }
    LaunchedEffect(interaction.lastCreatedFolderId) {
        val id = interaction.lastCreatedFolderId ?: return@LaunchedEffect
        if (interaction.folders.any { it.id == id }) stagedFolders = stagedFolders + id
    }
    val folderOptions = remember(interaction.folders, stagedFolders) {
        interaction.folders.map { folder ->
            com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderOption(
                folder.id, folder.title, folder.count, folder.id in stagedFolders,
            )
        }
    }
    val selectedCount = stagedFolders.size
    com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderSheet(
        show = ui.favSheet.value,
        state = com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderSheetUiState(
            title = "收藏到",
            description = if (selectedCount == 0) "勾选要保存到的收藏夹，点「完成」保存"
            else "已选 $selectedCount 个收藏夹 · 点「完成」保存",
            folders = folderOptions,
            loading = interaction.favoritesLoading,
            saving = interaction.savingFolders,
            creatingFolder = interaction.creatingFolder,
            createdFolderId = interaction.lastCreatedFolderId,
        ),
        onDismiss = { if (!interaction.savingFolders && !interaction.creatingFolder) ui.favSheet.value = false },
        onSelect = { id ->
            if (!interaction.savingFolders && !interaction.creatingFolder) {
                stagedFolders = if (id in stagedFolders) stagedFolders - id else stagedFolders + id
            }
        },
        onConfirm = {
            if (!interaction.savingFolders && !interaction.creatingFolder) actions.applyFolders(stagedFolders)
        },
        onCreateFolder = { title, isPublic -> actions.createFolder(title, isPublic) },
        maxBodyHeight = maxBodyHeight,
    )
}
