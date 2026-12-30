package com.aritxonly.bdfun

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.Lifecycle
import com.aritxonly.bdfun.core.application.ExitReason
import com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.design.releaseWindowBrightness
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.navigation.writeRoute
import com.aritxonly.bdfun.playback.LivePipHost
import com.aritxonly.bdfun.playback.createLivePageLifecycle
import com.aritxonly.bdfun.playback.createLiveWindowCoordinator
import com.aritxonly.bdfun.ui.BackgroundPlayback

class LiveRoomActivity : BdFunActivity() {
    override val usesPlaybackWindow = true
    override val managesEdgeToEdge = true
    override val playbackWindow by lazy { createLiveWindowCoordinator(playbackWindowAdapter) }
    internal val pipHost = LivePipHost()
    internal val foregroundOwnerToken by lazy { ForegroundPlaybackOwner(this) }
    internal val pageLifecycle by lazy { createLivePageLifecycle() }
    internal var latestPipParams: PictureInPictureParams? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pipHost.attach(this)
        applyHyperEdgeToEdge(darkStatusBar = true, darkNavigationBar = true)
        playbackWindow.onCreate()
        val route = readRouteIntent(intent) as? Route.LiveRoom
        val requestedRoomId = route?.roomId ?: 0L
        val background = BackgroundPlayback.state.value
        val fromCapsule = intent.getBooleanExtra(
            com.aritxonly.bdfun.ui.BackgroundPlaybackService.EXTRA_FROM_PLAYBACK_CAPSULE,
            false,
        )
        val restoreAudioOnly = (route?.restoreAudioOnly == true) ||
            (requestedRoomId > 0L && background.live.audioOnly &&
                background.live.roomId == requestedRoomId && (fromCapsule || background.detached))
        BackgroundPlayback.stopDetached()
        pageLifecycle.onPageCreated()
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!playbackWindow.handleBack()) exitLivePage()
                }
            },
        )
        setContent {
            LiveRoomTheme(AppGraph.settings) { LiveRoomRoute(this, requestedRoomId, initialAudioOnly = restoreAudioOnly) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        val prevRoomId = (readRouteIntent(this.intent) as? Route.LiveRoom)?.roomId ?: 0L
        super.onNewIntent(intent)
        setIntent(intent)
        val liveTarget = com.aritxonly.bdfun.ui.BackgroundPlaybackService.resolveLiveCapsuleRoute(intent, null)
        if (liveTarget is com.aritxonly.bdfun.ui.LiveCapsuleTarget.Live) {
            if (liveTarget.roomId != prevRoomId) {
                val background = BackgroundPlayback.state.value
                intent.writeRoute(
                    Route.LiveRoom(
                        roomId = liveTarget.roomId,
                        restoreAudioOnly = background.live.audioOnly && background.live.roomId == liveTarget.roomId,
                    ),
                )
                recreate()
            }
            return
        }
        if (intent.getBooleanExtra(com.aritxonly.bdfun.ui.BackgroundPlaybackService.EXTRA_FROM_PLAYBACK_CAPSULE, false) &&
            liveTarget is com.aritxonly.bdfun.ui.LiveCapsuleTarget.Video && liveTarget.route != null
        ) {
            startActivity(createRouteIntent(this, liveTarget.route))
            finish()
            return
        }
        val nextRoomId = (readRouteIntent(intent) as? Route.LiveRoom)?.roomId ?: 0L
        if (nextRoomId > 0L && nextRoomId != prevRoomId) recreate()
    }

    override fun onStop() {
        pageLifecycle.onStop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        pageLifecycle.onResume()
    }

    override fun onPause() {
        window.releaseWindowBrightness()
        pageLifecycle.onPause()
        super.onPause()
    }

    /** 统一直播间退出编排，与视频页共用 PlayerPageLifecycle。 */
    internal fun exitLivePage() {
        pageLifecycle.requestExit(ExitReason.Back)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        pageLifecycle.onUserLeaveHint()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        window.releaseWindowBrightness()
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pageLifecycle.onPictureInPictureModeChanged(
            inPictureInPicture = isInPictureInPictureMode,
            isActivityStopped = lifecycle.currentState == Lifecycle.State.CREATED,
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        pageLifecycle.onPageDestroyed()
    }

    companion object {
        internal const val EXTRA_FROM_LIVE_PAGE = "from_live_page"
    }
}
