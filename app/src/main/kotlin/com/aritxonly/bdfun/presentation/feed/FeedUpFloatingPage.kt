package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.TeakOverlayTopBarMaterial
import com.aritxonly.teakui.chrome.TeakGrabberStripHeight
import com.aritxonly.teakui.chrome.TeakPageSourceBox
import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.chrome.teakProgressiveBarBlur
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 窄屏 UP 页：全屏内容 + 悬浮头像顶栏。
 *
 * 顶栏背后是这一页自己的 backdrop 采样出的渐进模糊（和首页顶栏同一套材质参数），
 * 所以卡片会从模糊下面穿过去；顶栏高度用测量值决定列表的顶部留白，不写死。
 */
@Composable
internal fun FeedUpFloatingPage(
    feed: FeedUpFeedContext,
    ring: FeedAvatarRingState,
    statusTop: Dp,
    onExitUp: () -> Unit,
    pull: FeedUpPullController,
    interactive: Boolean,
    rootModifier: Modifier,
) {
    val density = LocalDensity.current
    var barHeightPx by remember { mutableIntStateOf(0) }
    val barContentTop = with(density) { barHeightPx.toDp() } + 8.dp
    val atTop by rememberFeedUpAtTop(feed.upListState)
    val headerProgress = rememberFeedUpHeaderProgress(atTop, LocalSettingsBindings.current.animationsEnabled)
    val pageBackground = MiuixTheme.colorScheme.background
    val backdrop = rememberLayerBackdrop(onDrawUnderlay = { drawRect(pageBackground) })
    val materialVisible by remember(headerProgress) {
        androidx.compose.runtime.derivedStateOf { headerProgress.value > 0f }
    }
    TeakRootLayerPage(rootModifier, backdrop) {
        val capture = if (materialVisible) Modifier.layerBackdrop(backdrop) else Modifier
        TeakPageSourceBox(Modifier.fillMaxSize().teakPageCapture().then(capture)) {
            UpPager(
                navigation = feed.navigation, state = feed.state, upListState = feed.upListState, actions = feed.actions,
                media = feed.media, liveMids = feed.liveMids, columns = feed.columns,
                contentPadding = PaddingValues(
                    start = TeakUiStyle.design.contentInset(8.dp),
                    // 拖拽条固定在顶栏下沿，占一行高度，列表内容从它下面开始。
                    top = barContentTop + TeakGrabberStripHeight,
                    end = TeakUiStyle.design.contentInset(8.dp),
                    bottom = 100.dp,
                ),
                tabKey = feed.tabKey, loggedIn = feed.loggedIn,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).onSizeChanged { barHeightPx = maxOf(barHeightPx, it.height) },
        ) {
            CompositionLocalProvider(LocalFeedAvatarScrollProgress provides headerProgress) {
                TeakOverlayTopBarMaterial(scrollProgress = headerProgress.value, fallback = {
                    if (materialVisible) {
                        val trimBottom = 15.dp * headerProgress.value.coerceIn(0f, 1f)
                        Box(Modifier.matchParentSize().padding(bottom = trimBottom).teakProgressiveBarBlur(
                            backdropOverride = backdrop, materialProgress = headerProgress,
                        ))
                    }
                }) {
                    FeedUpFloatingTopBar(feed, ring, statusTop, onExitUp)
                }
            }
        }
        // 拖拽条挂在顶栏下沿，属于这一页的固定顶栏而不是某个 UP 的列表：
        // 切换 UP 时它原地不动，也不会跟着旧页离开；整页退场时随一镜到底一起下移。
        if (interactive) {
            FeedUpExitGrabber(
                pull = pull,
                headerProgress = headerProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = barContentTop)
                    .height(TeakGrabberStripHeight),
            )
        }
    }
}

/** 窄屏 UP 页悬浮顶栏：左侧固定「全部动态」退出入口，右侧横向滚动切换关注 UP。 */
@Composable
private fun FeedUpFloatingTopBar(
    feed: FeedUpFeedContext,
    ring: FeedAvatarRingState,
    statusTop: Dp,
    onExitUp: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = TeakUiStyle.design.contentInset(8.dp) + 2.dp,
                top = statusTop + 4.dp,
                bottom = 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(vertical = 6.dp)) {
            AllFeedAvatar(onClick = onExitUp)
        }
        Box(
            Modifier
                .padding(start = 6.dp, end = 2.dp, bottom = 14.dp)
                .width(1.dp)
                .height(28.dp)
                .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.28f)),
        )
        FeedAvatarRow(
            state = feed.state,
            ring = ring,
            selectedMid = feed.navigation.avatarMid,
            onSelectUp = feed.navigation.selectUp,
            upAuthors = feed.authors,
            onExitUp = onExitUp,
            options = FeedAvatarRowOptions(
                includeLive = false,
                includeAll = false,
                snapRingOnEnter = true,
            ),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 8.dp,
                end = TeakUiStyle.design.contentInset(8.dp) + 2.dp,
                top = 6.dp,
                bottom = 6.dp,
            ),
        )
    }
}
