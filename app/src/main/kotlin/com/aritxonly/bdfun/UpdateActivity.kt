package com.aritxonly.bdfun

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.ui.ActivityDiscOptions
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.TeakActivityScaffold

class UpdateActivity : BdFunActivity() {
    private var forcedFromIntent by mutableStateOf(false)
    private var forceMessageFromIntent by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyForceIntent(intent)
        setContent {
            var effectiveForced by remember { mutableStateOf(forcedFromIntent) }
            LaunchedEffect(forcedFromIntent) {
                if (forcedFromIntent) effectiveForced = true
            }
            TeakActivityScaffold(
                settings = AppGraph.settings,
                onBack = { if (!effectiveForced) onBackPressedDispatcher.onBackPressed() },
                options = ActivityPageOptions(
                    title = if (effectiveForced) "需要更新" else "检查更新",
                    showBackButton = !effectiveForced,
                ),
                // 强制更新期间隐藏后台唱片，防止用户点浮窗跳入播放器绕过升级门禁。
                disc = ActivityDiscOptions(showBackgroundDisc = !effectiveForced),
            ) {
                UpdateScreenRoute(
                    forced = forcedFromIntent,
                    initialForceMessage = forceMessageFromIntent,
                    onForcedChanged = { effectiveForced = it },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyForceIntent(intent)
    }

    private fun applyForceIntent(target: Intent?) {
        val route = target?.let(::readRouteIntent) as? Route.Update
        val cached = UpdateEnforcementStore.readActive(this)
        forcedFromIntent = (route?.forced == true) || cached != null
        forceMessageFromIntent = route?.forceMessage.orEmpty()
            .ifBlank { cached?.message.orEmpty() }
    }
}
