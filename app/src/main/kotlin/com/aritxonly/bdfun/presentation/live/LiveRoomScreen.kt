package com.aritxonly.bdfun.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.LocalTeakPageScrollState
import com.aritxonly.teakui.chrome.TeakStatusBarScrollToTop
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState
import com.aritxonly.teakui.TeakMenuItem

@Composable
internal fun LiveRoomScreen(
    content: LiveRoomContent,
    actions: LiveRoomActions,
    player: com.aritxonly.bdfun.feature.live.presentation.LiveVideoOutput?,
    portraitStream: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val room = content.room
    val configuration = LocalConfiguration.current
    val landscape = !portraitStream && configuration.screenWidthDp > configuration.screenHeightDp
    val windowCoordinator = LocalPlaybackWindowCoordinator.current
    val windowState = windowCoordinator?.state?.collectAsStateWithLifecycle()?.value
    // 平板/展开折叠屏才进左右分屏；手机横屏仍保持原来的全屏直播，竖屏布局不动。
    val wideSplit = windowState?.wideSplit ?: (isTabletDevice(configuration.smallestScreenWidthDp) && landscape)
    val wideFullscreen = windowState?.wideFullscreen == true
    val ui = remember { LiveRoomUiStateHolder() }
    val menuState = remember { TeakMorphMenuState() }
    val render = LiveRoomRender(content, actions, player, menuState, ui)
    // 直播间不在 TeakPageScaffold 下：自带一个页面滚动状态，聊天列表绑定它，
    // 状态栏点击就能回到聊天顶部。点击区只铺状态栏一条，不盖播放器控件。
    val pageChrome = rememberTeakPageScrollState()

    TeakRootLayerPage(modifier = modifier.fillMaxSize().background(Color.Black), backdrop = null) {
        if (content.local.inPipMode) {
            render.LivePipStageContent()
            return@TeakRootLayerPage
        }
        CompositionLocalProvider(
            LocalTeakPageScrollState provides pageChrome,
            LocalRoomSeed provides rememberRoomSeed(room.cover),
        ) {
            when {
                wideSplit && wideFullscreen -> render.LandscapeLiveLayout { windowCoordinator?.setFullscreen(false) }
                wideSplit -> render.WideLiveLayout { windowCoordinator?.setFullscreen(true) }
                landscape -> render.LandscapeLiveLayout()
                else -> render.PortraitLiveLayout()
            }
        }
        // 面板打开时它排在点击区之后，手势先给面板。
        TeakStatusBarScrollToTop(pageState = pageChrome)
        // 面板形态跟随窗口（分屏用底部弹层），但字号档位必须和正在渲染的弹幕层一致：
        // 四种形态里只有竖屏用 inline 档，其余（手机横屏、平板分屏、分屏全屏）都是 fullscreen 档。
        render.LiveRoomPanels(landscape = !wideSplit && landscape, danmakuFullscreen = landscape)
        render.LiveRoomMenu()
        render.RoomSheet(landscape)
    }
}

@Composable
private fun LiveRoomRender.LivePipStageContent() {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (player != null) {
            LivePlayerSurface(player, Modifier.fillMaxSize())
        } else {
            LiveVideoPlaceholder(room, statusText, Modifier.fillMaxSize())
        }
        if (audioOnly) {
            LiveAudioOnlyBackdrop(room, Modifier.fillMaxSize())
        }
        val pipDanmaku = LocalSettingsBindings.current.pipDanmaku
        LiveDanmakuOverlay(
            messages = messages,
            playing = isPlaying,
            enabled = danmakuEnabled && !roomOffline &&
                com.aritxonly.bdfun.core.domain.shouldShowDanmakuInPlayer(pictureInPicture = true, pipDanmakuEnabled = pipDanmaku),
            fullscreen = true,
            roomEmotes = roomEmotes,
            sessionMuteFilter = ui.sessionMute::isMuted,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun LiveRoomRender.LiveRoomPanels(landscape: Boolean, danmakuFullscreen: Boolean) {
    val animationsEnabled = LocalSettingsBindings.current.animationsEnabled
    val enter = if (!animationsEnabled) EnterTransition.None else fadeIn() + slideInHorizontally { it / 4 }
    val exit = if (!animationsEnabled) ExitTransition.None else fadeOut() + slideOutHorizontally { it / 4 }
    AnimatedVisibility(visible = landscape && ui.settingsOpen, enter = enter, exit = exit) {
        LiveSettingsOverlay(
            landscape = true,
            qualities = qualities,
            currentQuality = currentQuality,
            audioOnly = audioOnly,
            onToggleAudioOnly = onToggleAudioOnly,
            onSelectQuality = { qn ->
                ui.settingsOpen = false
                onSelectQuality(qn)
            },
            onDismiss = { ui.settingsOpen = false },
        )
    }
    LiveSettingsPortraitSheet(
        show = !landscape && ui.settingsOpen,
        qualities = qualities,
        currentQuality = currentQuality,
        audioOnly = audioOnly,
        onToggleAudioOnly = onToggleAudioOnly,
        onSelectQuality = { qn ->
            ui.settingsOpen = false
            onSelectQuality(qn)
        },
        onDismiss = { ui.settingsOpen = false },
    )
    AnimatedVisibility(visible = landscape && ui.danmakuSettingsOpen, enter = enter, exit = exit) {
        LiveDanmakuSettingsOverlay(
            landscape = true,
            fullscreen = danmakuFullscreen,
            onDismiss = { ui.danmakuSettingsOpen = false },
        )
    }
    LiveDanmakuSettingsPortraitSheet(
        show = !landscape && ui.danmakuSettingsOpen,
        fullscreen = danmakuFullscreen,
        onDismiss = { ui.danmakuSettingsOpen = false },
    )
}

@Composable
internal fun LiveRoomRender.LiveRoomMenu() {
    val context = LocalContext.current
    val share = rememberSharePanel()
    TeakMorphMenuHost(menuState) { dismiss ->
        TeakMenuItem(text = "播放设置", onClick = { dismiss { onOpenSettings() } })
        TeakMenuItem(text = "弹幕设置", onClick = { dismiss { onOpenDanmakuSettings() } })
        TeakMenuItem(
            text = "画中画小窗",
            onClick = { dismiss { onEnterPip() } },
        )
        TeakMenuItem(
            text = "复制直播间链接",
            onClick = {
                val url = "https://live.bilibili.com/${room.roomId}"
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("直播间链接", url))
                dismiss { context.showToast("已复制直播间链接") }
            },
        )
        TeakMenuItem(
            text = "在浏览器中打开",
            onClick = {
                dismiss {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://live.bilibili.com/${room.roomId}"),
                            ),
                        )
                    }.onFailure { context.showToast("无法打开链接") }
                }
            },
        )
        TeakMenuItem(
            text = "分享直播间",
            onClick = { dismiss { share.open("https://live.bilibili.com/${room.roomId}") } },
        )
    }
}
