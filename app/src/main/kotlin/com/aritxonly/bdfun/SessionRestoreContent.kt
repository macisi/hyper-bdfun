package com.aritxonly.bdfun

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.PageCenteredLoading
import com.aritxonly.bdfun.ui.TeakActivityScaffold
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton

/** Delay account-bound page creation until the saved identity has been resolved. */
internal fun ComponentActivity.setSessionContent(content: @Composable () -> Unit) {
    setContent {
        val session = AppGraph.session
        if (!AppGraph.loginStatus.isLoggedIn() || session.resolved || session.value != null) {
            content()
        } else {
            val scope = rememberCoroutineScope()
            TeakActivityScaffold(settings = AppGraph.settings, onBack = { finish() },
                options = ActivityPageOptions(title = "正在恢复登录")) {
                if (session.refreshing || !session.restoreFailed) {
                    PageCenteredLoading()
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("登录状态恢复失败，请检查网络后重试")
                        TextButton(
                            text = "重试",
                            onClick = { scope.launch { AppGraph.refreshSession() } },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
        }
    }
}
