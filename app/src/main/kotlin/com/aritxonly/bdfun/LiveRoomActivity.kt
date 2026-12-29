package com.aritxonly.bdfun

import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import com.aritxonly.bdfun.core.domain.shouldPauseForVideoPageExit
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.playback.ACTION_LIVE_PIP_AUDIO_ONLY
import com.aritxonly.bdfun.playback.ACTION_LIVE_PIP_TOGGLE_PLAY
import com.aritxonly.bdfun.playback.applyPlaybackPageExit
import com.aritxonly.bdfun.playback.tryEnterLivePip
import com.aritxonly.bdfun.ui.BackgroundPlayback
import com.aritxonly.bdfun.design.releaseWindowBrightness
import com.aritxonly.bdfun.core.domain.shouldDeferPipToSystemAutoEnter

class LiveRoomActivity : BdFunActivity() {
    override val managesOrientationOnConfigurationChange = true
    override val managesEdgeToEdge = true
    internal var liveAudioOnlyActive: Boolean = false
    internal var liveRoomOffline: Boolean = false
    internal var pipMode by mutableStateOf(false)
    internal var latestPipParams: PictureInPictureParams? = null
    internal var onPipTogglePlay: (() -> Unit)? = null
    internal var onPipAudioOnly: (() -> Unit)? = null
    internal var onPipStopAndClose: (() -> Unit)? = null
    internal var onPauseForExit: (() -> Unit)? = null
    internal var isLivePlaying: () -> Boolean = { false }
    private var pipReceiverRegistered = false
    private var portraitLocked = false

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_LIVE_PIP_TOGGLE_PLAY -> onPipTogglePlay?.invoke()
                ACTION_LIVE_PIP_AUDIO_ONLY -> onPipAudioOnly?.invoke()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        AppGraph.pictureInPicturePages.closeOthers(this)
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

    override fun onStart() {
        super.onStart()
        if (!pipReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_LIVE_PIP_TOGGLE_PLAY)
                addAction(ACTION_LIVE_PIP_AUDIO_ONLY)
            }
            registerReceiver(pipActionReceiver, filter, RECEIVER_NOT_EXPORTED)
            pipReceiverRegistered = true
        }
    }

    override fun onStop() {
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipActionReceiver) }
            pipReceiverRegistered = false
        }
        val settings = AppGraph.settings
        if (shouldPauseForVideoPageExit(!settings.continueAfterVideoExit, isFinishing, isChangingConfigurations)) {
            BackgroundPlayback.cancelHandOff()
            onPauseForExit?.invoke()
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        BackgroundPlayback.stopKeepAlive()
    }

    override fun onPause() {
        window.releaseWindowBrightness()
        val playback = BackgroundPlayback.state.value
        // 退页时的保活已在 exitLivePage() 的 finish() 前预启；此处只处理非退页的退后台/小窗场景。
        if (!isFinishing && (AppGraph.settings.backgroundPlay || isInPictureInPictureMode) &&
            playback.active && playback.playback.playWhenReady
        ) {
            BackgroundPlayback.startKeepAlive(this)
        }
        super.onPause()
    }

    /** 统一直播间退出编排，与视频页共用 continueAfterVideoExit 与 exitVideoControl 策略。 */
    internal fun exitLivePage() {
        val settings = AppGraph.settings
        val returningToLive = intent?.getBooleanExtra(EXTRA_FROM_LIVE_PAGE, false) == true
        val canContinue = settings.continueAfterVideoExit && !liveRoomOffline && isLivePlaying()
        applyPlaybackPageExit(
            continueAfterExit = canContinue,
            returningToPlayer = returningToLive,
            exitVideoControl = settings.exitVideoControl,
            pause = { onPauseForExit?.invoke() },
            enterPip = {
                if (liveAudioOnlyActive) false
                else latestPipParams?.let { tryEnterLivePip(it) } == true
            },
        )
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val settings = AppGraph.settings
        if (!settings.backgroundPlay || !settings.backgroundPip || liveAudioOnlyActive) return
        if (isFinishing || isInPictureInPictureMode) return
        val session = BackgroundPlayback.state.value
        if (!session.active || !session.playback.playWhenReady) return
        val params = latestPipParams ?: return
        // 系统已声明跟手自动进小窗时不再手动请求，否则会打断系统缩窗动画。
        if (shouldDeferPipToSystemAutoEnter(params.isAutoEnterEnabled)) return
        tryEnterLivePip(params)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        window.releaseWindowBrightness()
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode = isInPictureInPictureMode
        val pages = AppGraph.pictureInPicturePages
        if (isInPictureInPictureMode) {
            pages.enter(this) { closeLivePipPage(removeTask = false) }
            return
        }
        pages.exit(this)
        if (lifecycle.currentState == Lifecycle.State.CREATED) {
            closeLivePipPage(removeTask = true)
        }
    }

    private fun closeLivePipPage(removeTask: Boolean) {
        if (isFinishing || isDestroyed) return
        BackgroundPlayback.cancelHandOff()
        onPipStopAndClose?.invoke()
        if (removeTask) finishAndRemoveTask() else finish()
    }

    override fun onDestroy() {
        AppGraph.pictureInPicturePages.exit(this)
        super.onDestroy()
    }

    /** 竖屏直播流锁竖屏；普通横屏流回到系统默认方向策略。 */
    internal fun syncStreamOrientation(portrait: Boolean) {
        if (isInPictureInPictureMode || isFinishing) return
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
