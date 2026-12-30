package com.aritxonly.bdfun

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import com.aritxonly.bdfun.core.application.ExitReason
import com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner
import com.aritxonly.bdfun.design.releaseWindowBrightness
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.playback.LivePipHost
import com.aritxonly.bdfun.playback.createLivePageLifecycle
import com.aritxonly.bdfun.ui.BackgroundPlayback

class LiveRoomActivity : BdFunActivity() {
    override val managesOrientationOnConfigurationChange = true
    override val managesEdgeToEdge = true
    internal val pipHost = LivePipHost()
    internal val foregroundOwnerToken by lazy { ForegroundPlaybackOwner(this) }
    internal val pageLifecycle by lazy { createLivePageLifecycle() }
    internal var latestPipParams: PictureInPictureParams? = null
    private var portraitLocked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pipHost.attach(this)
        applyHyperEdgeToEdge(darkStatusBar = true, darkNavigationBar = true)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val requestedRoomId = intent.getLongExtra(EXTRA_ROOM_ID, 0L)
        val background = BackgroundPlayback.state.value
        val fromCapsule = intent.getBooleanExtra(
            com.aritxonly.bdfun.ui.BackgroundPlaybackService.EXTRA_FROM_PLAYBACK_CAPSULE,
            false,
        )
        val restoreAudioOnly = intent.getBooleanExtra(EXTRA_RESTORE_LIVE_AUDIO_ONLY, false) ||
            (requestedRoomId > 0L && background.live.audioOnly &&
                background.live.roomId == requestedRoomId && (fromCapsule || background.detached))
        BackgroundPlayback.stopDetached()
        pageLifecycle.onPageCreated()
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = exitLivePage()
            },
        )
        setContent {
            LiveRoomTheme(AppGraph.settings) { LiveRoomRoute(this, requestedRoomId, initialAudioOnly = restoreAudioOnly) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        val prevRoomId = this.intent.getLongExtra(EXTRA_ROOM_ID, 0L)
        super.onNewIntent(intent)
        setIntent(intent)
        val liveTarget = com.aritxonly.bdfun.ui.BackgroundPlaybackService.resolveLiveCapsuleRoute(intent, null)
        if (liveTarget is com.aritxonly.bdfun.ui.LiveCapsuleTarget.Live) {
            if (liveTarget.roomId != prevRoomId) {
                val background = BackgroundPlayback.state.value
                intent.putExtra(EXTRA_ROOM_ID, liveTarget.roomId)
                intent.putExtra(
                    EXTRA_RESTORE_LIVE_AUDIO_ONLY,
                    background.live.audioOnly && background.live.roomId == liveTarget.roomId,
                )
                recreate()
            }
            return
        }
        if (intent.getBooleanExtra(com.aritxonly.bdfun.ui.BackgroundPlaybackService.EXTRA_FROM_PLAYBACK_CAPSULE, false) &&
            liveTarget is com.aritxonly.bdfun.ui.LiveCapsuleTarget.Video && liveTarget.route != null
        ) {
            startActivity(com.aritxonly.bdfun.navigation.createRouteIntent(this, liveTarget.route))
            finish()
            return
        }
        val nextRoomId = intent.getLongExtra(EXTRA_ROOM_ID, 0L)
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

    /** 竖屏直播流锁竖屏；普通横屏流回到系统默认方向策略。 */
    internal fun syncStreamOrientation(portrait: Boolean) {
        if (pageLifecycle.state.value.inPip || isFinishing) return
        if (portrait) {
            val upright = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            if (requestedOrientation != upright) requestedOrientation = upright
        } else if (portraitLocked) {
            applyIdleOrientation()
        }
        portraitLocked = portrait
    }

    companion object {
        const val EXTRA_ROOM_ID = "room_id"
        internal const val EXTRA_FROM_LIVE_PAGE = "from_live_page"
        internal const val EXTRA_RESTORE_LIVE_AUDIO_ONLY = "restore_live_audio_only"
    }
}
