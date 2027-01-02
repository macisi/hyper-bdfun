package com.aritxonly.bdfun.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.domain.isBgmTag
import com.aritxonly.bdfun.core.domain.resolvedTopicId
import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoTag
import com.aritxonly.bdfun.feature.music.application.BgmDiscoveryStateHolder
import com.aritxonly.bdfun.navigateToTopic
import com.aritxonly.bdfun.navigateToVideo
import kotlinx.coroutines.launch

/**
 * 发现音乐半屏宿主：仅通过 [LocalVideoPageState.current.dependencies.bgm] 显式获取仓储，
 * 不访问全局 `AppGraph.*`；区分竖屏信息流（`navigateToVideo`）与普通详情页（`onBrowseRelated`）。
 */
@Composable
internal fun MusicDiscoverySheetHost(
    input: VideoDetailSheetInput,
    page: VideoPagePresentationState,
    portraitActive: Boolean,
    maxBodyHeight: Dp,
) {
    val context = LocalContext.current
    val detail = input.content.read.detail
    val aid = detail?.aid?.takeIf { it > 0L } ?: input.content.video.aid
    val cid = input.content.selection.cid.takeIf { it > 0L } ?: detail?.cid ?: input.content.video.cid
    val currentBvid = detail?.bvid?.ifBlank { input.content.video.bvid } ?: input.content.video.bvid
    val requestedMusicId = input.ui.bgmSheetMusicId.value
    val currentUi by rememberUpdatedState(input.ui)
    val currentPage by rememberUpdatedState(page)
    val currentOnBrowseRelated by rememberUpdatedState(input.onBrowseRelated)
    val scope = rememberCoroutineScope()
    val holder = remember(page.dependencies.bgm, scope) {
        BgmDiscoveryStateHolder(
            repository = page.dependencies.bgm,
            scope = scope,
            isLoggedIn = { currentPage.dependencies.comments.session.value != null },
        )
    }
    val state by holder.state.collectAsStateWithLifecycle()
    val currentState by rememberUpdatedState(state)

    // 先检查视频/分 P 是否切换再决定是否 open，避免切换瞬间用旧 musicId 发请求或把 cid 置 0。
    LaunchedEffect(holder, requestedMusicId, aid, cid, currentBvid) {
        if (requestedMusicId.isNullOrBlank()) return@LaunchedEffect
        val opened = currentState
        val switchedTarget = opened.cid > 0L && cid > 0L && (opened.aid != aid || opened.cid != cid)
        if (switchedTarget) {
            currentUi.bgmSheetMusicId.value = null
            return@LaunchedEffect
        }
        if (aid > 0L && cid > 0L) {
            holder.open(aid = aid, cid = cid, initialMusicId = requestedMusicId)
        }
    }
    val openVideo: (VideoItem) -> Unit = { target ->
        currentUi.bgmSheetMusicId.value = null
        openMusicVideo(context, currentPage, currentBvid, portraitActive, target, currentOnBrowseRelated)
    }
    val actions = remember(holder, context, scope, currentBvid, portraitActive, state.detail) {
        MusicDiscoverySheetActions(
            onSelectTrack = holder::selectTrack,
            onShowInfo = holder::showInfo,
            onShowComments = holder::showComments,
            onNavigateBack = holder::navigateBack,
            onOpenVideo = { openVideo(it.toVideoItem()) },
            onOpenMv = { mvBvid -> openVideo(buildMvVideoItem(mvBvid, state.detail)) },
            onShare = { music -> shareMusic(context, music) },
            onToggleWish = {
                scope.launch { holder.toggleWishListen()?.let { context.showToast(it) } }
            },
            onLoadMoreVideos = holder::loadMoreVideos,
            onRefresh = holder::refreshCurrent,
            onRetryDetail = holder::retryDetail,
            onRetryVideos = holder::retryVideos,
        )
    }
    MusicDiscoverySheet(requestedMusicId != null, state, actions, { input.ui.bgmSheetMusicId.value = null }, maxBodyHeight)
}

private fun openMusicVideo(
    context: Context,
    page: VideoPagePresentationState,
    currentBvid: String,
    portraitActive: Boolean,
    target: VideoItem,
    onBrowseRelated: (VideoItem) -> Unit,
) {
    when {
        target.bvid.isBlank() -> context.showToast("该视频暂不支持播放")
        target.bvid == currentBvid -> context.showToast("正在播放该视频")
        portraitActive -> {
            page.pauseAll()
            navigateToVideo(context, target, openedFromPlayer = true)
        }
        else -> onBrowseRelated(target)
    }
}

private fun buildMvVideoItem(mvBvid: String, detail: BgmDetail?): VideoItem = VideoItem(
    bvid = mvBvid,
    aid = detail?.mvAid ?: 0L,
    title = detail?.title.orEmpty(),
    cover = detail?.coverUrl.orEmpty(),
    ownerName = detail?.artist.orEmpty(),
    ownerFace = "",
    ownerMid = 0L,
    play = detail?.listenPv ?: 0L,
    danmaku = 0L,
    duration = 0,
    pubdate = 0L,
)

private fun shareMusic(context: Context, music: BgmDetail) {
    val url = "https://music.bilibili.com/h5/music-detail?music_id=${music.musicId}"
    val artistSuffix = music.artist.takeIf { it.isNotBlank() }?.let { " - $it" }.orEmpty()
    context.startActivity(buildSystemShareChooserIntent(context, "推荐音乐《${music.title}》$artistSuffix\n$url"))
}

/** 统一处理视频详情/竖屏详情的 BGM 与话题标签点击。 */
internal fun handleDiscoveryTagClick(
    context: Context,
    page: VideoPagePresentationState,
    ui: VideoDetailUiStateHolder,
    tag: VideoTag,
) {
    val topicId = tag.resolvedTopicId()
    when {
        tag.isBgmTag() -> ui.bgmSheetMusicId.value = tag.musicId
        topicId > 0L -> {
            page.pauseAll()
            navigateToTopic(context, topicId, tag.name)
        }
    }
}
