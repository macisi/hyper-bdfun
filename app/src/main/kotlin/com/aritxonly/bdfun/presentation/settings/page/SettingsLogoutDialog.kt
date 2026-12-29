package com.aritxonly.bdfun.ui

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.design.HyperAlertDialog
import com.aritxonly.bdfun.design.HyperDialogButton
import com.aritxonly.bdfun.feature.settings.application.SettingsBrowserStateHolder

@Composable
internal fun SettingsLogoutDialog(browser: SettingsBrowserStateHolder, onLogout: () -> Unit) {
    val state by browser.state.collectAsStateWithLifecycle()
    HyperAlertDialog(show = state.confirmLogout, onDismissRequest = browser::cancelLogout,
        miuixTitle = "退出登录？", miuixSummary = "确认退出当前账号？",
        confirmButton = {
            HyperDialogButton(
                text = "退出登录",
                onClick = {
                    if (browser.state.value.confirmLogout) {
                        browser.cancelLogout()
                        onLogout()
                    }
                },
                destructive = true,
            )
        }, dismissButton = {
            HyperDialogButton(text = "取消", onClick = browser::cancelLogout)
        })
}
