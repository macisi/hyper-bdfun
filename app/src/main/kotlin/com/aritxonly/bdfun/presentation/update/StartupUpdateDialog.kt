package com.aritxonly.bdfun.presentation.update

import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.bdfun.design.HyperAlertDialog
import com.aritxonly.bdfun.design.HyperDialogButton

@Composable
internal fun StartupUpdateDialog(release: UpdateRelease?, onDismiss: () -> Unit, onOpenUpdate: () -> Unit) {
    HyperAlertDialog(
        show = release != null,
        miuixTitle = release?.let { "发现新版本 ${it.version.name}" },
        miuixSummary = "已有新版本可下载，是否查看更新日志？",
        onDismissRequest = onDismiss,
        confirmButton = {
            HyperDialogButton(
                text = "查看更新",
                onClick = {
                    onDismiss()
                    onOpenUpdate()
                },
                primary = true,
            )
        },
        dismissButton = {
            HyperDialogButton(text = "稍后", onClick = onDismiss)
        },
    )
}
