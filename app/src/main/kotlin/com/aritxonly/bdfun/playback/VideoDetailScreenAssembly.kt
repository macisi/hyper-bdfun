package com.aritxonly.bdfun.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.MainActivity
import com.aritxonly.bdfun.TeakOneTake
import com.aritxonly.bdfun.core.application.ExitReason

@Composable
internal fun videoDetailScreenPorts(): VideoDetailScreenPorts {
    val page = LocalVideoPageState.current
    val collection by page.dependencies.localCollection.state.collectAsState()
    return VideoDetailScreenPorts(rememberVideoDetailStatePorts(), rememberVideoCollapseHost(), page.automaticQuality,
        publishBvid = { page.currentBvid = it }, load = rememberVideoDetailLoadPorts(),
        effects = videoDetailEffectPorts(), actionHost = videoDetailActionHost(),
        slots = VideoDetailScreenSlots(
            layout = { frame ->
                VideoScreenLayout(frame.request, frame.presentation, frame.events, frame.pager, frame.inlineLayout,
                    frame.holders, frame.content, frame.actions, frame.scope)
            },
            sheets = { input -> VideoDetailSheets(input) },
        ),
        localCollectionFor = { bvid ->
            val local = collection.takeIf { it.items.size > 1 && it.items.any { item -> item.bvid == bvid } }
                ?: com.aritxonly.bdfun.core.application.LocalVideoCollection()
            local.items to local.title
        },
    )
}

@Composable
private fun rememberVideoDetailStatePorts(): VideoDetailStatePorts {
    val page = LocalVideoPageState.current
    return VideoDetailStatePorts(page.dependencies.controllers, page.readCache,
        page.dependencies.progress, page.settings)
}

@Composable
private fun rememberVideoDetailLoadPorts(): VideoDetailLoadPorts {
    val page = LocalVideoPageState.current
    return VideoDetailLoadPorts({ page.dependencies.downloads }, page.settings, page.dependencies.log)
}

@Composable
private fun rememberVideoCollapseHost(): VideoCollapseHost {
    val page = LocalVideoPageState.current
    return remember(page) {
        VideoCollapseHost({ page.commentThreadVisible }, { page.pauseAll() },
            page.dependencies.background::togglePlayPause, { page.playerCollapseScroll = it })
    }
}

@Composable
private fun videoDetailEffectPorts(): VideoDetailEffectPorts {
    val page = LocalVideoPageState.current
    val background = page.dependencies.background
    val activity = TeakOneTake.findActivity(LocalContext.current)
    LaunchedEffect(page.audioOnly) {
        background.updateAudioOnlyMode(page.audioOnly)
    }
    return VideoDetailEffectPorts(page, { page.dependencies.sentHistory },
        updateBackground = { item, detail, cid, quality ->
            background.updateInfo(video = item, title = item.title, author = item.ownerName, cover = item.cover)
            background.updateSession(video = item, detail = detail, currentCid = cid, qualityId = quality)
        },
        ownsBackgroundPlayback = { activity != null && background.ownsForeground(activity) })
}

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
private fun videoDetailActionHost(): VideoDetailActionHost =
    AndroidVideoDetailActionHost(rememberSharePanel(), LocalContext.current, LocalVideoPageState.current)
