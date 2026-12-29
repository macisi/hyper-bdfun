package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.onboarding.application.*
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.settings.TeakSettingsCard
import com.aritxonly.teakui.settings.TeakSettingsSwitchRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun BasicPage(settings: OnboardingBasicSettings, actions: OnboardingActions, onBack: () -> Unit, onStart: () -> Unit) {
    val scroll = rememberScrollState()
    val guideState = remember { TeakPageScrollState() }
    LaunchedEffect(scroll.value) { guideState.update(firstVisibleItemIndex = 0, offsetPx = scroll.value.toFloat()) }
    GuidePageFrame(onBack = onBack) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(4.dp))
            TeakLargeTitle(title = "基础设置", pageState = guideState, topSpacer = 0.dp)
            Spacer(Modifier.height(8.dp))
            MiuixTheme(
                colors = hyperSettingsColors(MiuixTheme.colorScheme),
                textStyles = hyperSettingsTextStyles(MiuixTheme.textStyles),
            ) {
                OnboardingAppearanceCard(settings, actions)
                OnboardingLayoutCard(settings, actions)
                OnboardingPlaybackCard(settings, actions)
            }
            Spacer(Modifier.height(24.dp))
        }
        GuidePrimaryPill(text = "继续", modifier = Modifier.widthIn(max = 336.dp).fillMaxWidth(), onClick = onStart)
        Spacer(Modifier.height(44.dp))
    }
}

@Composable
private fun OnboardingAppearanceCard(settings: OnboardingBasicSettings, actions: OnboardingActions) {
    TeakSettingsCard(title = "外观", modifier = Modifier.fillMaxWidth()) {
        NeoThemeModePicker(
            mode = settings.darkMode.coerceIn(0, 2),
            onSelectMode = actions::setDarkMode,
        )
    }
}

@Composable
private fun OnboardingPlaybackCard(settings: OnboardingBasicSettings, actions: OnboardingActions) {
    TeakSettingsCard(title = "播放", modifier = Modifier.fillMaxWidth()) {
        TeakSettingsSwitchRow(
            title = "退出播放页后继续播放",
            description = "与设置页同一个开关，适用于视频页与直播间，关闭后离开页面立即暂停",
            checked = settings.continueAfterVideoExit,
            onCheckedChange = { actions.setContinueAfterVideoExit(it) },
        )
        TeakSettingsSwitchRow(
            title = "后台播放",
            description = "退出 App 或锁屏后继续播放，与视频页「更多」里的后台播放相同",
            checked = settings.continueAfterAppExit,
            onCheckedChange = { actions.setContinueAfterAppExit(it) },
        )
    }
}

@Composable
private fun OnboardingLayoutCard(settings: OnboardingBasicSettings, actions: OnboardingActions) {
    TeakSettingsCard(title = "布局与效果", modifier = Modifier.fillMaxWidth()) {
        TeakSettingsSwitchRow(
            title = "抬高底栏",
            description = "解决未开启安卓导航条时底栏位置过低",
            checked = settings.bottomBarRaise,
            onCheckedChange = { actions.setBottomBarRaise(it) },
        )
        TeakSettingsSwitchRow(
            title = "回到顶部控件",
            checked = settings.scrollTopEnabled,
            onCheckedChange = { actions.setScrollTopEnabled(it) },
        )
        TeakSettingsSwitchRow(
            title = "高级材质",
            description = "关闭后玻璃控件改为纯色，低端机更流畅",
            checked = settings.blurEnabled,
            onCheckedChange = { actions.setBlurEnabled(it) },
        )
    }
}
