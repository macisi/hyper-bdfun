package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Immutable
internal data class SessionPendingBindings(
    val loading: Boolean = false,
    val restoreFailed: Boolean = false,
    val onRetry: () -> Unit = {},
)

@Composable
internal fun SessionPendingState(
    loading: Boolean,
    statusBarTop: Dp,
    onRetry: () -> Unit,
    loadingLabel: String = "正在加载账号资料…",
    failedLabel: String = "账号资料加载失败，请检查网络后重试",
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = statusBarTop, bottom = 110.dp, start = 24.dp, end = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            MiuixLoadingRow(verticalPadding = 0.dp, label = loadingLabel)
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = failedLabel,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    fontSize = 14.sp,
                )
                TextButton(
                    text = "重试",
                    onClick = onRetry,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}
