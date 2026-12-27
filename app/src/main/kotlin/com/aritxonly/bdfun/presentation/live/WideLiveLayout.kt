package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.*
import com.aritxonly.teakui.chrome.TeakPageRecording
import com.aritxonly.teakui.chrome.teakPageCapture
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 平板/宽屏直播：照视频详情页的左右分屏。
 *
 * 左边是保持 16:9 画面的播放器和它自己的一套手势/控件，右边是常驻的
 * 主播信息、弹幕列表和输入条。竖屏与手机横屏仍走原来的布局，这里只新增宽屏分支。
 */
@Composable
internal fun LiveRoomRender.WideLiveLayout(
    onToggleFullscreen: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val smallestWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp
        val detailsWidth = com.aritxonly.bdfun.core.domain.resolveSplitSidePaneWidthDp(
            totalWidthDp = maxWidth.value,
            smallestWidthDp = smallestWidthDp,
        ).dp
        Row(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .teakPageCapture()
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                    .background(Color.Black),
            ) {
                LiveVideoStageContent(
                    fullscreen = true,
                    onChromeToggleFullscreen = onToggleFullscreen,
                    onChromeBack = onBack,
                    splitScreen = true,
                )
            }
            Column(
                modifier = Modifier
                    .width(detailsWidth)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .roomGlow(),
            ) {
                TeakPageRecording {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.fillMaxWidth().background(MiuixTheme.colorScheme.surfaceContainer),
                    ) {
                        LiveTopBar(
                            room = room,
                            following = following,
                            menuState = menuState,
                            onBack = onBack,
                            onFollow = onFollow,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                    ) {
                        LiveChatList(
                            messages = messages,
                            enabled = danmakuEnabled,
                            muteState = ui.sessionMute,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.height(76.dp + liveInputBottomRaise()))
                }
            }
        }
        LiveInputBar(
            onSend = onSend, onLike = onLike,
            modifier = Modifier.align(Alignment.BottomEnd).width(detailsWidth),
            liked = liked, onGifts = { ui.panel = LivePanel.Gifts },
        )
    }
}
