package com.aritxonly.bdfun.ui

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.assist.VideoAssistSnapshot
import com.aritxonly.bdfun.assist.buildAiDragClipData
import com.aritxonly.bdfun.assist.captureCurrentWindowFrame
import com.aritxonly.bdfun.assist.copyAiContextToClipboard
import com.aritxonly.bdfun.assist.shareAiContextFiles
import com.aritxonly.bdfun.assist.writeAiMarkdownFile
import com.aritxonly.bdfun.core.domain.VideoAiContextBundle
import com.aritxonly.bdfun.core.domain.VideoAiContextInput
import com.aritxonly.bdfun.core.domain.VideoAiContextOptions
import com.aritxonly.bdfun.core.domain.buildVideoAiContext
import com.aritxonly.bdfun.core.domain.videoCommentTarget
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.feature.video.application.loadAiSummary
import com.aritxonly.bdfun.feature.video.application.loadExportSubtitles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class CachedAiExportMaterials(
    val cid: Long = 0L,
    val subtitles: List<SubtitleCue> = emptyList(),
    val subtitleLanguage: String = "",
    val topComments: List<CommentItem> = emptyList(),
    val loaded: Boolean = false,
)

@Composable
internal fun VideoDetailSheets(input: VideoDetailSheetInput) {
    val ui = input.ui
    val content = input.content
    val interaction = content.interaction
    val actions = input.actions
    val page = LocalVideoPageState.current
    val session = page.dependencies.comments.session
    val sheetMaxHeight = rememberVideoSheetMaxHeight(
        playerBottomPx = if (ui.fullscreen.value) 0f else page.playerBottomPx,
        fullscreen = ui.fullscreen.value,
    )
    SyncVideoAssistSnapshot(page = page, content = content)
    LaunchedEffect(ui.fullscreen.value) {
        if (ui.fullscreen.value) ui.aiSummarySheet.value = false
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

@Composable
private fun VideoAiSummarySheetHost(
    input: VideoDetailSheetInput,
    page: VideoPagePresentationState,
    maxBodyHeight: Dp,
) {
    val ui = input.ui
    val content = input.content
    val detail = content.read.detail
    val cid = content.selection.cid.takeIf { it > 0L } ?: detail?.cid ?: content.video.cid
    val visible = ui.aiSummarySheet.value
    val context = LocalContext.current

    var toggles by remember { mutableStateOf(VideoAiExportToggleState()) }
    var cached by remember { mutableStateOf(CachedAiExportMaterials()) }
    var contextLoading by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var snapshotPosMs by remember { mutableLongStateOf(0L) }
    var cachedMdEntry by remember { mutableStateOf<Pair<VideoAiContextBundle, Uri>?>(null) }

    LaunchedEffect(visible, detail?.bvid, detail?.aid, cid, content.metadata.subtitles.size) {
        if (!visible || detail == null || cid <= 0L) return@LaunchedEffect
        snapshotPosMs = page.danmakuProgressMs.coerceAtLeast(0L)
        val bvid = detail.bvid.ifBlank { content.video.bvid }
        val upMid = detail.ownerMid.takeIf { it > 0L } ?: content.video.ownerMid
        launch { input.session.loadAiSummary(bvid = bvid, cid = cid, upMid = upMid) }
        val needMaterials = cached.cid != cid || !cached.loaded ||
            (cached.subtitles.isEmpty() && content.metadata.subtitles.isNotEmpty())
        if (needMaterials) {
            contextLoading = true
            try {
                val (cues, lang, comments) = loadExportMaterials(detail, input.session, page)
                cached = CachedAiExportMaterials(cid, cues, lang, comments, loaded = true)
            } finally {
                contextLoading = false
            }
        }
    }

    val materials = cached.takeIf { it.cid == cid } ?: CachedAiExportMaterials(cid = cid)
    val sheetState = rememberAiSummarySheetState(
        content = content,
        cid = cid,
        snapshotPosMs = snapshotPosMs,
        materials = materials,
        toggles = toggles,
        contextLoading = contextLoading,
        sharing = sharing,
    )
    LaunchedEffect(visible, sheetState.bundle) {
        cachedMdEntry = null
        val currentBundle = sheetState.bundle
        if (visible && currentBundle != null) {
            val uri = withContext(Dispatchers.IO) { writeAiMarkdownFile(context, currentBundle) }
            cachedMdEntry = uri?.let { currentBundle to it }
        }
    }
    val sheetActions = rememberVideoAiSheetActions(
        ui = ui,
        page = page,
        bvid = detail?.bvid?.ifBlank { content.video.bvid } ?: content.video.bvid,
        cachedMdEntry = cachedMdEntry,
        sharing = sharing,
        onSharingChange = { sharing = it },
        onUpdateToggles = { toggles = it },
    )
    VideoAiSummarySheet(
        visible = visible,
        state = sheetState,
        actions = sheetActions,
        onDismiss = { ui.aiSummarySheet.value = false },
        maxBodyHeight = maxBodyHeight,
    )
}

@Composable
private fun rememberAiSummarySheetState(
    content: VideoScreenContent,
    cid: Long,
    snapshotPosMs: Long,
    materials: CachedAiExportMaterials,
    toggles: VideoAiExportToggleState,
    contextLoading: Boolean,
    sharing: Boolean,
): VideoAiSummarySheetState {
    val detail = content.read.detail
    val metadata = content.metadata
    val subtitles = materials.subtitles.ifEmpty { metadata.subtitleCues }
    val subtitleLang = materials.subtitleLanguage.ifBlank { metadata.selectedSubtitle?.label.orEmpty() }
    val chapters = if (metadata.chapterCid == cid) metadata.chapters else emptyList()
    val danmaku = if (content.read.danmakuCid == cid) content.read.danmaku else emptyList()
    val aiSummary = metadata.aiSummary?.takeIf { metadata.aiSummaryCid == cid }
    val bundle: VideoAiContextBundle? = remember(
        detail, cid, snapshotPosMs, metadata.tags, chapters,
        aiSummary, subtitles, subtitleLang, materials.topComments, danmaku, toggles,
    ) {
        detail?.let { currentDetail ->
            buildVideoAiContext(
                input = VideoAiContextInput(
                    detail = currentDetail,
                    currentCid = cid,
                    positionMs = snapshotPosMs,
                    tags = metadata.tags,
                    chapters = chapters,
                    aiSummary = aiSummary,
                    subtitles = subtitles,
                    subtitleLanguage = subtitleLang,
                    topComments = materials.topComments,
                    danmaku = danmaku,
                ),
                options = VideoAiContextOptions(
                    includeComments = toggles.includeComments,
                    includeDanmakuPeaks = toggles.includeDanmakuPeaks,
                    includeCurrentProgress = toggles.includeCurrentProgress,
                ),
            )
        }
    }
    return VideoAiSummarySheetState(
        aiSummaryLoading = metadata.aiSummaryLoading,
        aiSummary = aiSummary,
        contextLoading = contextLoading,
        signals = VideoAiSignalStats(
            subtitleCount = subtitles.size,
            subtitleLanguage = subtitleLang,
            chapterCount = chapters.size,
            topCommentCount = materials.topComments.size,
            danmakuCount = danmaku.size,
            positionMs = snapshotPosMs,
        ),
        toggles = toggles,
        bundle = bundle,
        sharing = sharing,
    )
}

@Composable
private fun rememberVideoAiSheetActions(
    ui: VideoDetailUiStateHolder,
    page: VideoPagePresentationState,
    bvid: String,
    cachedMdEntry: Pair<VideoAiContextBundle, Uri>?,
    sharing: Boolean,
    onSharingChange: (Boolean) -> Unit,
    onUpdateToggles: (VideoAiExportToggleState) -> Unit,
): VideoAiSummarySheetActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestBvid by rememberUpdatedState(bvid)
    val latestMdEntry by rememberUpdatedState(cachedMdEntry)
    val latestSharing by rememberUpdatedState(sharing)
    val latestOnSharingChange by rememberUpdatedState(onSharingChange)
    val latestOnUpdateToggles by rememberUpdatedState(onUpdateToggles)
    return remember(context, scope, ui, page) {
        VideoAiSummarySheetActions(
            onSeekTo = { ms ->
                page.seekAction?.invoke(ms)
                ui.aiSummarySheet.value = false
            },
            onUpdateToggles = { latestOnUpdateToggles(it) },
            onCopyPlainText = { currentBundle -> copyAiContextToClipboard(context, currentBundle.plainText) },
            onShareMarkdown = { currentBundle, withScreenshot ->
                if (!latestSharing) {
                    latestOnSharingChange(true)
                    scope.launch {
                        try {
                            val mdUri = latestMdEntry?.takeIf { it.first == currentBundle }?.second
                                ?: withContext(Dispatchers.IO) { writeAiMarkdownFile(context, currentBundle) }
                            val window = context.findActivityWindow()
                            val frameUri = if (withScreenshot && window != null) {
                                captureCurrentWindowFrame(context, window, latestBvid, page.playerBottomPx)
                            } else null
                            shareAiContextFiles(context, currentBundle, mdUri, frameUri)
                        } finally {
                            latestOnSharingChange(false)
                        }
                    }
                }
            },
            onBuildDragClipData = { currentBundle ->
                val mdUri = latestMdEntry?.takeIf { it.first == currentBundle }?.second
                    ?: writeAiMarkdownFile(context, currentBundle)
                buildAiDragClipData(context, currentBundle, mdUri)
            },
        )
    }
}

private suspend fun loadExportMaterials(
    detail: com.aritxonly.bdfun.core.model.video.VideoDetail,
    session: com.aritxonly.bdfun.feature.video.application.VideoDetailSession,
    page: VideoPagePresentationState,
): Triple<List<SubtitleCue>, String, List<CommentItem>> = coroutineScope {
    val target = videoCommentTarget(detail)
    val subTask = async { session.loadExportSubtitles() }
    val commentTask = async {
        runCatching { page.dependencies.comments.topComments(target.oid, target.type) }
            .getOrDefault(emptyList())
    }
    val exported = subTask.await()
    Triple(exported.cues, exported.language, commentTask.await())
}

private tailrec fun Context.findActivityWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findActivityWindow()
    else -> null
}
