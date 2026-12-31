package com.aritxonly.bdfun.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.assist.buildAiDragClipData
import com.aritxonly.bdfun.assist.copyAiContextToClipboard
import com.aritxonly.bdfun.assist.saveAiFrameBitmap
import com.aritxonly.bdfun.assist.shareAiContextFiles
import com.aritxonly.bdfun.assist.writeAiMarkdownFile
import com.aritxonly.bdfun.core.domain.VideoAiContextBundle
import com.aritxonly.bdfun.core.domain.VideoAiContextInput
import com.aritxonly.bdfun.core.domain.VideoAiContextOptions
import com.aritxonly.bdfun.core.domain.buildVideoAiContext
import com.aritxonly.bdfun.core.domain.videoCommentTarget
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.feature.video.application.VideoDetailSession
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

private data class AiBundleRuntimeState(
    val content: VideoScreenContent,
    val cid: Long,
    val materials: CachedAiExportMaterials,
    val toggles: VideoAiExportToggleState,
)

@Composable
internal fun VideoAiSummarySheetHost(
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
    val sheetState = rememberAiSummarySheetState(content, cid, snapshotPosMs, materials, toggles, contextLoading, sharing)
    LaunchedEffect(visible, sheetState.bundle) {
        cachedMdEntry = null
        val currentBundle = sheetState.bundle
        if (visible && currentBundle != null) {
            val uri = withContext(Dispatchers.IO) { writeAiMarkdownFile(context, currentBundle) }
            cachedMdEntry = uri?.let { currentBundle to it }
        }
    }
    val runtime = AiBundleRuntimeState(content, cid, materials, toggles)
    val bvid = detail?.bvid?.ifBlank { content.video.bvid } ?: content.video.bvid
    val upMid = detail?.ownerMid?.takeIf { it > 0L } ?: content.video.ownerMid
    val sheetActions = rememberVideoAiSheetActions(
        ui = ui, page = page, bvid = bvid, cid = cid, upMid = upMid,
        session = input.session, runtime = runtime, cachedMdEntry = cachedMdEntry,
        sharing = sharing, onSharingChange = { sharing = it }, onUpdateToggles = { toggles = it },
    )
    VideoAiSummarySheet(
        visible = visible,
        state = sheetState,
        actions = sheetActions,
        onDismiss = { ui.aiSummarySheet.value = false },
        maxBodyHeight = maxBodyHeight,
    )
}

private fun buildBundleForPosition(runtime: AiBundleRuntimeState, positionMs: Long): VideoAiContextBundle? {
    val detail = runtime.content.read.detail ?: return null
    val metadata = runtime.content.metadata
    val cid = runtime.cid
    val subtitles = runtime.materials.subtitles.ifEmpty { metadata.subtitleCues }
    val subtitleLang = runtime.materials.subtitleLanguage.ifBlank { metadata.selectedSubtitle?.label.orEmpty() }
    val chapters = if (metadata.chapterCid == cid) metadata.chapters else emptyList()
    val danmaku = if (runtime.content.read.danmakuCid == cid) runtime.content.read.danmaku else emptyList()
    val aiSummary = metadata.aiSummary?.takeIf { metadata.aiSummaryCid == cid }
    return buildVideoAiContext(
        input = VideoAiContextInput(
            detail = detail, currentCid = cid, positionMs = positionMs,
            tags = metadata.tags, chapters = chapters, aiSummary = aiSummary,
            subtitles = subtitles, subtitleLanguage = subtitleLang,
            topComments = runtime.materials.topComments, danmaku = danmaku,
        ),
        options = VideoAiContextOptions(
            includeComments = runtime.toggles.includeComments,
            includeDanmakuPeaks = runtime.toggles.includeDanmakuPeaks,
            includeCurrentProgress = runtime.toggles.includeCurrentProgress,
        ),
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
    val aiSummaryError = metadata.aiSummaryError?.takeIf { metadata.aiSummaryCid == cid || metadata.aiSummaryCid == 0L }
    val bundle: VideoAiContextBundle? = remember(
        detail, cid, snapshotPosMs, metadata.tags, chapters,
        aiSummary, subtitles, subtitleLang, materials.topComments, danmaku, toggles,
    ) {
        buildBundleForPosition(AiBundleRuntimeState(content, cid, materials, toggles), snapshotPosMs)
    }
    return VideoAiSummarySheetState(
        aiSummaryLoading = metadata.aiSummaryLoading,
        aiSummary = aiSummary,
        aiSummaryError = aiSummaryError,
        contextLoading = contextLoading,
        signals = VideoAiSignalStats(
            subtitleCount = subtitles.size, subtitleLanguage = subtitleLang,
            chapterCount = chapters.size, topCommentCount = materials.topComments.size,
            danmakuCount = danmaku.size, positionMs = snapshotPosMs,
        ),
        toggles = toggles,
        bundle = bundle,
        sharing = sharing,
        estimatedCharCount = bundle?.plainText?.length ?: 0,
        previewText = bundle?.plainText?.take(600).orEmpty(),
    )
}

@Composable
private fun rememberVideoAiSheetActions(
    ui: VideoDetailUiStateHolder,
    page: VideoPagePresentationState,
    bvid: String,
    cid: Long,
    upMid: Long,
    session: VideoDetailSession,
    runtime: AiBundleRuntimeState,
    cachedMdEntry: Pair<VideoAiContextBundle, Uri>?,
    sharing: Boolean,
    onSharingChange: (Boolean) -> Unit,
    onUpdateToggles: (VideoAiExportToggleState) -> Unit,
): VideoAiSummarySheetActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestBvid by rememberUpdatedState(bvid)
    val latestCid by rememberUpdatedState(cid)
    val latestUpMid by rememberUpdatedState(upMid)
    val latestRuntime by rememberUpdatedState(runtime)
    val latestMdEntry by rememberUpdatedState(cachedMdEntry)
    val latestSharing by rememberUpdatedState(sharing)
    val latestOnSharingChange by rememberUpdatedState(onSharingChange)
    val latestOnUpdateToggles by rememberUpdatedState(onUpdateToggles)
    return remember(context, scope, ui, page, session) {
        VideoAiSummarySheetActions(
            onSeekTo = { ms ->
                page.seekAction?.invoke(ms)
                ui.aiSummarySheet.value = false
            },
            onUpdateToggles = { latestOnUpdateToggles(it) },
            onCopyPlainText = { fallback ->
                val fresh = buildBundleForPosition(latestRuntime, page.danmakuProgressMs.coerceAtLeast(0L)) ?: fallback
                copyAiContextToClipboard(context, fresh.plainText)
            },
            onShareMarkdown = { fallback, withScreenshot ->
                if (!latestSharing) {
                    latestOnSharingChange(true)
                    scope.launch {
                        try {
                            shareFreshBundle(context, page, latestRuntime, fallback, latestMdEntry, latestBvid, withScreenshot)
                        } finally {
                            latestOnSharingChange(false)
                        }
                    }
                }
            },
            // 严禁在主线程回退同步写盘；未缓存好时仅传 null 由 buildAiDragClipData 降级纯文本。
            onBuildDragClipData = { currentBundle ->
                val mdUri = latestMdEntry?.takeIf { it.first == currentBundle }?.second
                buildAiDragClipData(context, currentBundle, mdUri)
            },
            onRetryOfficialSummary = {
                session.loadAiSummary(bvid = latestBvid, cid = latestCid, upMid = latestUpMid, force = true)
            },
            onCopyOfficialSummary = { text ->
                if (copyAiContextToClipboard(context, text)) showAiToast(context, "已复制官方总结")
            },
            onDragTapHint = { showAiToast(context, "请长按并拖动到分屏 / 小窗 AI 或笔记应用") },
        )
    }
}

private suspend fun shareFreshBundle(
    context: Context,
    page: VideoPagePresentationState,
    runtime: AiBundleRuntimeState,
    fallback: VideoAiContextBundle,
    cachedMdEntry: Pair<VideoAiContextBundle, Uri>?,
    bvid: String,
    withScreenshot: Boolean,
) {
    val freshBundle = buildBundleForPosition(runtime, page.danmakuProgressMs.coerceAtLeast(0L)) ?: fallback
    val mdUri = cachedMdEntry?.takeIf { it.first == freshBundle }?.second
        ?: withContext(Dispatchers.IO) { writeAiMarkdownFile(context, freshBundle) }
    val frameUri = if (withScreenshot) {
        val captured = withContext(Dispatchers.IO) { page.captureVideoFrame?.invoke() }
        val saved = captured?.let { saveAiFrameBitmap(context, it, bvid) }
        if (saved == null) {
            showAiToast(context, "当前画面受保护或未就绪，已仅分享 .md")
        }
        saved
    } else null
    if (!shareAiContextFiles(context, freshBundle, mdUri, frameUri)) {
        showAiToast(context, "未找到可用的分享应用")
    }
}

private fun showAiToast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private suspend fun loadExportMaterials(
    detail: VideoDetail,
    session: VideoDetailSession,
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
