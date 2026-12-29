package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
fun BindVideoDetailEffects(
    request: VideoScreenRequest, content: VideoScreenContent,
    holders: VideoScreenStateHolders, actions: VideoDetailViewActions, pager: PagerState,
    load: VideoDetailLoadPorts, ports: VideoDetailEffectPorts,
    presentation: VideoScreenPresentation, portraitVideo: Boolean = false,
) {
    val detail = content.read.detail
    val currentCid = content.selection.cid
    val controllers = holders.controllers
    val ui = holders.ui
    var fullscreen by ui.fullscreen
    BindVideoAuthor(detail, content.loggedIn, holders.metadata, controllers.interaction, ui, holders.description)
    LaunchedEffect(content.interaction) {
        val current = content.interaction
        val d = current.detail ?: return@LaunchedEffect
        controllers.readCache.updateVideo(d.bvid) { cached ->
            cached.copy(
                interaction = cached.interaction.copy(liked = current.liked, coined = current.coined,
                    favorited = current.favorited),
                counts = cached.counts.copy(like = current.likeCount, coin = current.coinCount,
                    favorite = current.favoriteCount),
            )
        }
    }
    val portrait = LocalPortraitMode.current
    // 非全屏、非竖屏详情弹窗的根页面返回交给 VideoActivityContent 的 PredictiveBackHandler，保留跟手缩放/位移退场。
    BackHandler(enabled = fullscreen || portrait?.detailTab != null) {
        when {
            portrait?.detailTab != null -> portrait.detailTab = null
            fullscreen && portrait?.directExit != null -> portrait.directExit?.invoke()
            fullscreen -> fullscreen = false
        }
    }
    LoadInitialVideo(request.video, request.defaultQuality, request.epId, request.seasonId, controllers, ui, load)
    BindVideoPageMetadata(
        detail,
        currentCid,
        content.loggedIn,
        holders.metadata,
        controllers.interaction,
        ui,
        content.read.localItems.isNotEmpty(),
        autoSelectSubtitles = load.settings.subtitlesEnabled,
    )
    RegisterVideoDanmakuSender(detail, currentCid, holders.metadata, controllers.detail, ports)
    BindVideoFullscreenState(
        ui = ui,
        autoRotate = presentation.autoRotate,
        autoFullscreen = presentation.autoFullscreen,
        portraitFullscreen = com.aritxonly.bdfun.core.domain.shouldUsePortraitFullscreen(
            portraitVideo, presentation.portraitVideoFullscreenPortrait,
        ),
        sensorFullscreenRequest = presentation.sensorFullscreenRequest,
    )
    BindBackgroundVideoMetadata(request.video, detail, currentCid, content.selection.quality, ports)
    ReconcileVideoPager(pager)
}
