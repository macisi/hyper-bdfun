package com.aritxonly.bdfun.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.MainActivity
import com.aritxonly.bdfun.playback.applyPlaybackPageExit
import com.aritxonly.bdfun.playback.buildFallbackVideoPipParams
import com.aritxonly.bdfun.playback.logVideoExitState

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
    override fun requestHandOff() = page.dependencies.background.requestHandOff()
    override fun openHome() {
        val activity = context as? com.aritxonly.bdfun.VideoActivity
        val launchHome = {
            // 主界面可能被多层视频页盖住（相关推荐连开），用 CLEAR_TOP 一次清到主壳。
            AppGraph.mainTabRequests.requestHome()
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
            )
            (context as? android.app.Activity)?.finish()
            Unit
        }
        if (activity == null) {
            launchHome()
            return
        }
        // 回首页会清掉整个视频页栈，因此 returningToPlayer 固定为 false。
        val settings = AppGraph.settings
        activity.applyPlaybackPageExit(
            continueAfterExit = settings.continueAfterVideoExit,
            returningToPlayer = false,
            exitVideoControl = settings.exitVideoControl,
            pause = { page.pauseFor(activity) },
            enterPip = {
                val params = activity.pipHost.latestParams ?: buildFallbackVideoPipParams(activity)
                activity.requestVideoPip(params)
            },
            onAction = { action, willContinue ->
                activity.logVideoExitState("openHome action=$action willContinue=$willContinue")
            },
            finishAfterExit = launchHome,
        )
    }
}

@Composable
internal fun videoDetailActionHost(): VideoDetailActionHost =
    AndroidVideoDetailActionHost(rememberSharePanel(), LocalContext.current, LocalVideoPageState.current)
