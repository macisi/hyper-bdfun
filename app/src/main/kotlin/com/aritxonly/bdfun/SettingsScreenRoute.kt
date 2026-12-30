package com.aritxonly.bdfun

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.ui.SettingsDependencies
import com.aritxonly.bdfun.ui.SettingsDestination
import com.aritxonly.bdfun.ui.SettingsNavigation
import com.aritxonly.bdfun.ui.SettingsScreen
import com.aritxonly.bdfun.ui.showToast

@Composable
internal fun SettingsScreenRoute(activity: ComponentActivity) {
    val dependencies = remember { SettingsDependencies(AppGraph::settingsCdnStateHolder, AppGraph.mineLayout) }
    SettingsScreen(AppGraph.settings,
        SettingsNavigation({ activity.finish() }, { AppGraph.logout(); activity.finish() },
            { destination -> openSettingsDestination(activity, destination) },
            { url -> openSettingsWebLink(activity, url) }, { activity.showToast(it) }),
        dependencies, AppGraph.loginStatus.isLoggedIn(), AppGraph.settings.indexed,
    )
}

private fun openSettingsDestination(context: ComponentActivity, destination: SettingsDestination) {
    when (destination) {
        SettingsDestination.Update -> context.startActivity(createRouteIntent(context, Route.Update()))
        SettingsDestination.Discussion -> openSettingsTelegramGroup(context)
        SettingsDestination.QqGroup -> openSettingsQqGroup(context)
        SettingsDestination.Changelog -> navigateToChangelog(context)
        SettingsDestination.Help -> navigateToHelp(context)
        SettingsDestination.Onboarding -> navigateToOnboarding(context)
        SettingsDestination.Donation -> navigateToDonation(context)
        SettingsDestination.Credits -> navigateToCredits(context)
        SettingsDestination.Project -> openSettingsWebLink(context, "https://github.com/macisi/hyper-bdfun")
        SettingsDestination.Logs -> openLogs(context)
        SettingsDestination.LivePreview -> navigateToLiveRoom(context)
    }
}

private fun openSettingsWebLink(context: ComponentActivity, url: String) {
    runCatching { openInAppWebPage(context, url) }
        .onFailure { context.showToast("无法打开链接") }
}

/** 与原入口相同：先尝试 Telegram；无客户端再交给系统。 */
private fun openSettingsTelegramGroup(context: ComponentActivity) {
    val uri = Uri.parse("https://t.me/+tQrDYf-hb702ZjM1")
    val telegram = Intent(Intent.ACTION_VIEW, uri).setPackage("org.telegram.messenger")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(telegram) }.isSuccess) return
    runCatching { openInAppWebPage(context, uri.toString()) }
        .onFailure { context.showToast("无法打开链接") }
}

internal const val BdFunQqGroup = "852442572"

/** QQ 群：先走 mqqapi 打开群卡片，没装 QQ 就退回网页。 */
internal fun openSettingsQqGroup(context: android.content.Context) {
    val group = BdFunQqGroup
    val qqScheme = Uri.parse(
        "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$group&card_type=group&source=qrcode",
    )
    val qqIntent = Intent(Intent.ACTION_VIEW, qqScheme).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(qqIntent) }.isSuccess) return
    val web = Uri.parse("https://qun.qq.com/")
    runCatching { openInAppWebPage(context, web.toString()) }
        .onFailure { context.showToast("无法打开 QQ，请确认已安装 QQ") }
}
