package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.cast.CastDialog
import com.aritxonly.bdfun.cast.CastRequestState
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.resolveEffectiveVideoOutputMode
import com.aritxonly.bdfun.core.domain.SettingsRepository
import com.aritxonly.bdfun.core.domain.parseVideoFrameRate
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

/** 平台动作/资源按原页面装配；各getter与slot保留原条件分支中的读取时机。 */
@Composable
internal fun rememberPlayerRenderPorts(
    playback: VideoPlaybackPlatform, media: VideoMediaInput, presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions, ui: VideoPlayerUiStateHolder,
): PlayerRenderPorts {
    val context = LocalContext.current
    val page = LocalVideoPageState.current
    val settings = page.settings
    val hdrDanmakuScale = bindPlayerDisplayAndPlaybackPolicies(
        playback = playback, media = media, fullscreen = presentation.fullscreen,
        ui = ui, settings = settings, pictureInPicture = presentation.pictureInPicture,
    )
    val viewer = AppGraph.session.value
    val currentCid = presentation.fullscreenInfo.currentCid
    val chapterThumbnailFrame: @Composable (Long, Modifier) -> Boolean = remember(media.bvid, currentCid) {
        { position, modifier -> PlayerChapterThumbnailFrame(media.bvid, currentCid, position, modifier) }
    }
    val fullscreenChrome = rememberFullscreenChromeAssembly(chapterThumbnailFrame)
    val listenUi = LocalAudioListenUi.current
    val sourceCoordinator = LocalPlayerSourceCoordinator.current
    val fsActions = VideoFullscreenActionBindings(
        context, playback, presentation.fullscreenInfo, actions, ui, page,
        onCast = rememberCastRequest(media, presentation.fullscreenInfo.currentCid),
        dolbyVision = {
            resolveEffectiveVideoOutputMode(
                playback.videoOutputTarget.value?.mode,
                playback.telemetry.value.dynamicRange,
            ) == PlaybackVideoOutputMode.DolbyVision
        },
        onSleepTimerCountdown = listenUi.listenPorts.sleepTimer.setCountdown,
        listenUi = listenUi,
        onSelectAudioPreference = { sourceCoordinator?.selectAudioPreference(it) },
    ).create()
    val castUrl = CastRequestState.url
    val castMaxHeight = rememberVideoSheetMaxHeight(if (presentation.fullscreen) 0f else page.playerBottomPx, presentation.fullscreen)
    CastDialog(visible = castUrl != null, url = castUrl, onDismiss = CastRequestState::clear, maxBodyHeight = castMaxHeight)
    val cdnSettings = remember { AppGraph.settingsCdnStateHolder() }
    DisposableEffect(cdnSettings) { onDispose { cdnSettings.close() } }
    val effectiveDanmakuOpacity = (settings.danmakuOpacity * hdrDanmakuScale).coerceIn(0.15f, 1f)
    val playerAccent = BdFunPalette.brand(settings.colorStyle, dark = true)
    return PlayerRenderPorts(
        page = page,
        gestures = PlayerGestureOptions({ settings.gestureBrightnessVolume }, { settings.boostDefaultSpeed },
            { settings.gestureCenterFullscreen }, { settings.gestureBoostSwipe }, { settings.vibrationEnabled }),
        fullscreenActions = fsActions,
        picture = VideoPictureSettings(settings.progressBarMode, settings.hotDanmakuEnabled, playerAccent, settings.danmakuStroke,
            hotDanmakuTextScale = if (presentation.fullscreen) settings.danmakuScaleFullscreen else settings.danmakuScaleInline,
            danmakuOpacity = effectiveDanmakuOpacity, playIcon = TeakIcon.PlayerPlay,
            chapterProgressAlwaysVisible = settings.chapterProgressAlwaysVisible,
            pipSubtitles = settings.pipSubtitles),
        surface = rememberPlayerSurfaceSlots(hdrDanmakuScale),
        feedback = playerFeedbackSlots(playback, media.bvid, currentCid, chapterThumbnailFrame) {
            settings.showFullscreenRecommendations
        },
        cover = { cover, modifier -> InlinePlayerCover(cover, modifier) },
        inlineAppearance = { inlinePlayerAppearance(playerAccent) },
        fullscreenVisuals = {
            PlayerFullscreenVisuals(
                fullscreenChrome.appearance, fullscreenChrome.slots, settings.danmakuOn, settings.backgroundPlay,
                settings.chapterProgressAlwaysVisible, { settings.chapterProgressAlwaysVisible = it },
                settings.pipSubtitles, { settings.pipSubtitles = it }, castMaxHeight, viewer?.vip == true,
            )
        },
        danmakuComposer = PlayerDanmakuComposePorts(
            { page.styledDanmakuSender },
            allowVipColor = viewer?.vip == true,
            allowUpIdentity = viewer != null && viewer.mid > 0 && viewer.mid == page.danmakuOwnerMid,
        ),
        danmakuOverlays = { visible ->
            if (visible && !settings.danmakuBlockAdvanced && !ui.fsAudioOnly.value) {
                SpecialVideoDanmakuOverlay(media.danmaku, playback, ui, page.aid, presentation.fullscreenInfo.currentCid)
                if (settings.videoInteraction) {
                    PlayerCommandOverlays(playback, page.aid, presentation, actions.interaction, ui, fullscreenChrome.slots.avatar)
                }
            }
            DanmakuSelectionActions(playback, presentation.fullscreenInfo.currentCid)
        },
        inlineMore = {
            PlayerInlineMore(playback, media, presentation, actions, fsActions, ui, cdnSettings, viewer?.vip == true)
        },
    )
}

@Composable
private fun bindPlayerDisplayAndPlaybackPolicies(
    playback: VideoPlaybackPlatform,
    media: VideoMediaInput,
    fullscreen: Boolean,
    ui: VideoPlayerUiStateHolder,
    settings: SettingsRepository,
    pictureInPicture: Boolean = false,
): Float {
    val tunneledPlayback = settings.tunneledPlayback
    LaunchedEffect(playback, tunneledPlayback) {
        playback.setTunneledPlayback(tunneledPlayback)
    }
    val outputTarget by playback.videoOutputTarget.collectAsStateWithLifecycle()
    val telemetry by playback.telemetry.collectAsStateWithLifecycle()
    val outputMode = resolveEffectiveVideoOutputMode(outputTarget?.mode, telemetry.dynamicRange)
    val pipAllowsDanmaku = com.aritxonly.bdfun.core.domain.shouldShowDanmakuInPlayer(pictureInPicture, settings.pipDanmaku)
    val danmakuActive = settings.danmakuOn && pipAllowsDanmaku && !ui.fsAudioOnly.value && media.danmaku.isNotEmpty()
    val highRefreshDanmaku = danmakuActive && !settings.danmakuLowRefresh
    val fallbackVideoFps = remember(media.quality?.frameRate) {
        parseVideoFrameRate(media.quality?.frameRate)
    }
    val danmakuAlphaScale = BindOnlinePlayerWindowDisplay(
        playback = playback,
        ui = ui,
        fullscreen = fullscreen,
        audioOnly = ui.fsAudioOnly.value,
        outputMode = outputMode,
        danmakuActive = danmakuActive,
        highRefreshDanmaku = highRefreshDanmaku,
        fallbackVideoFps = fallbackVideoFps,
        enabled = settings.smartRefresh,
    )
    com.aritxonly.bdfun.playback.BindVideoPipParams(
        playback = playback,
        media = media,
        ui = ui,
        settings = settings,
    )
    return danmakuAlphaScale
}

@Composable
private fun BoxScope.PlayerCommandOverlays(
    playback: VideoPlaybackPlatform,
    aid: Long,
    presentation: VideoPlayerPresentation,
    interaction: VideoInteractionActions,
    ui: VideoPlayerUiStateHolder,
    avatar: @Composable (String, Modifier) -> Unit,
) {
    val info = presentation.fullscreenInfo
    DanmakuCommandOverlay(
        playback, aid, info.currentCid, interaction, info.liked,
        authorMid = info.authorMid,
        authorFace = info.authorFace,
        followed = info.followed,
        avatar = avatar,
        chrome = CommandPlayerChrome(
            fullscreen = presentation.fullscreen,
            controlsVisible = ui.controlsVisible.value,
            modalVisible = ui.fsPanelTransitionVisible.value || ui.fsInputOpen.value,
        ),
    )
}

private fun playerFeedbackSlots(
    playback: VideoPlaybackPlatform, bvid: String, cid: Long,
    chapterThumbnailFrame: @Composable (Long, Modifier) -> Boolean,
    showFullscreenRecommendations: () -> Boolean,
) = PlayerFeedbackSlots(
    buffering = { modifier ->
        if (LocalPortraitMode.current?.active == true) {
            com.aritxonly.teakui.chrome.TeakLoadingIndicator(modifier = modifier, label = "正在加载…")
        } else TvBuffering(modifier = modifier, tvSize = 26.4.dp, transferredBytes = { playback.transferredBytes })
    },
    seekThumbnail = { position, modifier -> PlayerSeekThumbnail(bvid, cid, position, modifier) },
    endedRecommendations = playerEndedRecommendationSlots,
    showFullscreenRecommendations = showFullscreenRecommendations,
    seekFilmstrip = { position, cancelArmed, modifier ->
        PlayerSeekFilmstrip(bvid, cid, position, modifier, cancelArmed)
    },
    chapterThumbnailFrame = chapterThumbnailFrame,
)

private fun inlinePlayerAppearance(accentColor: androidx.compose.ui.graphics.Color) = InlinePlayerAppearance(
    TeakIcon.PlayerPlay, accentColor, TeakIcon.PlayerNext,
)

@Composable
private fun InlinePlayerCover(cover: String, modifier: Modifier) {
    AsyncImage(model = rememberImageRequest(cover, size = PLAYER_COVER_CACHE_SIZE), contentDescription = null,
        contentScale = ContentScale.Crop, modifier = modifier)
}

@Composable
private fun rememberPlayerSurfaceSlots(hdrDanmakuAlphaScale: Float = 1f): PlayerSurfaceSlots {
    val clampedScale = hdrDanmakuAlphaScale.coerceIn(0.15f, 1f)
    return remember(clampedScale) {
        PlayerSurfaceSlots { items, position, playing, speed, modifier, fullscreen, hotPresentation, hit, ownedCid ->
            DanmakuLayer(
                items = items,
                positionMs = position,
                playing = playing,
                playbackSpeed = speed,
                modifier = modifier,
                fullscreen = fullscreen,
                hotPresentation = hotPresentation,
                hit = hit,
                ownedCid = ownedCid,
                hdrAlphaScale = clampedScale,
            )
        }
    }
}
