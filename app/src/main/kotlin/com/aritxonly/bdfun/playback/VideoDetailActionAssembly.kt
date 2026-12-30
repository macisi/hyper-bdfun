package com.aritxonly.bdfun.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.MainActivity
import com.aritxonly.bdfun.core.application.ExitReason

private class AndroidVideoDetailActionHost(
    private val sharePanel: SharePanel, private val context: Context, private val page: VideoPagePresentationState,
) : VideoDetailActionHost {
    override val settings get() = page.settings
    override val downloads get() = page.dependencies.downloads
    override var progressMs: Long
        get() = page.danmakuProgressMs
        set(value) { page.danmakuProgressMs = value }
    override fun defaultVideoQuality(): Int = com.aritxonly.bdfun.core.domain.defaultVideoQuality(
        AppGraph.networkSource.isCellular(), settings.wifiQualityPreference, settings.cellularQualityPreference,
    )
    override fun showToast(text: String) = context.showToast(text)
    override fun share(text: String, aid: Long, epId: Long) = sharePanel.open(text, aid, epId)
    override fun openHome() {
        val activity = context as? com.aritxonly.bdfun.VideoActivity
        if (activity != null) {
            activity.pageLifecycle.requestExit(ExitReason.OpenHome)
            return
        }
        AppGraph.mainTabRequests.requestHome()
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
        )
        (context as? android.app.Activity)?.finish()
    }
}

@Composable
internal fun videoDetailActionHost(): VideoDetailActionHost =
    AndroidVideoDetailActionHost(rememberSharePanel(), LocalContext.current, LocalVideoPageState.current)
