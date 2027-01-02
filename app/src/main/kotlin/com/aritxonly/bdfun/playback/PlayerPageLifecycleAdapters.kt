package com.aritxonly.bdfun.playback

import android.app.Activity
import android.content.Intent
import androidx.compose.runtime.staticCompositionLocalOf
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.MainActivity
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.application.BackgroundSessionSnapshot
import com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner
import com.aritxonly.bdfun.core.application.LifecycleBackgroundPort
import com.aritxonly.bdfun.core.application.LifecycleLogger
import com.aritxonly.bdfun.core.application.PageFinishReason
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlayerLifecycleSettingsPort
import com.aritxonly.bdfun.core.application.PlayerPageHostPort
import com.aritxonly.bdfun.core.application.PlayerPageLifecycle
import com.aritxonly.bdfun.core.domain.SettingsRepository
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.ui.BackgroundPlaybackStateHolder

internal val LocalPlayerPageLifecycle = staticCompositionLocalOf<PlayerPageLifecycle> {
    error("播放页必须提供 PlayerPageLifecycle")
}

internal fun VideoActivity.createVideoPageLifecycle(): PlayerPageLifecycle = PlayerPageLifecycle(
    owner = this,
    host = VideoPageHostAdapter(this),
    settings = SettingsLifecycleAdapter(AppGraph.settings),
    background = AndroidLifecycleBackgroundAdapter(this, AppGraph.backgroundPlayback),
    pipPages = AppGraph.pictureInPicturePages,
    pauseRegistry = AppGraph.playbackPauses,
    logger = LifecycleLogger { tag, msg -> LogCollector.record(tag, msg) },
)

internal fun LiveRoomActivity.createLivePageLifecycle(): PlayerPageLifecycle = PlayerPageLifecycle(
    owner = this,
    host = LivePageHostAdapter(this),
    settings = SettingsLifecycleAdapter(AppGraph.settings),
    background = AndroidLifecycleBackgroundAdapter(this, AppGraph.backgroundPlayback, foregroundOwnerToken),
    pipPages = AppGraph.pictureInPicturePages,
    pauseRegistry = AppGraph.playbackPauses,
    logger = LifecycleLogger { tag, msg -> LogCollector.record(tag, msg) },
)

private class SettingsLifecycleAdapter(
    private val settings: SettingsRepository,
) : PlayerLifecycleSettingsPort {
    override val backgroundPlay: Boolean get() = settings.backgroundPlay
    override val backgroundPip: Boolean get() = settings.backgroundPip
    override val continueAfterExit: Boolean get() = settings.continueAfterVideoExit
    override val exitVideoControl: Int get() = settings.exitVideoControl
}

private class AndroidLifecycleBackgroundAdapter(
    private val activity: Activity,
    private val background: BackgroundPlaybackStateHolder,
    private val foregroundOwnerToken: ForegroundPlaybackOwner? = null,
) : LifecycleBackgroundPort {
    override fun sessionSnapshot(): BackgroundSessionSnapshot {
        val st = background.state.value
        return BackgroundSessionSnapshot(
            active = st.active,
            playWhenReady = st.playback.playWhenReady,
            ended = st.playback.ended,
        )
    }

    override fun ownsForeground(): Boolean = background.ownsForeground(activity)
    override fun startKeepAlive() = background.startKeepAlive(activity)
    override fun stopKeepAlive() = background.stopKeepAlive()
    override fun requestHandOff() = background.requestHandOff()
    override fun cancelHandOff() = background.cancelHandOff()
    override fun isHandOffRequestedFor(controller: PlaybackController): Boolean =
        background.shouldHandOff(controller)

    override fun cancelHandOffFor(controller: PlaybackController) =
        background.cancelHandOff(controller)

    override fun onAudioOnlyChanged(enabled: Boolean) {
        background.updateAudioOnlyMode(enabled)
    }

    override fun stopDetached() = background.stopDetached()

    override fun detachForeground() {
        foregroundOwnerToken?.let(background::detach)
    }
}

private class VideoPageHostAdapter(
    private val activity: VideoActivity,
) : PlayerPageHostPort {
    override val isFinishing: Boolean get() = activity.isFinishing
    override val isChangingConfigurations: Boolean get() = activity.isChangingConfigurations
    override val isDestroyed: Boolean get() = activity.isDestroyed
    override fun isReturningToPlayer(): Boolean = activity.browsing.session.isReturningToPlayer

    override fun isSystemAutoEnterPipEnabled(): Boolean {
        val params = activity.pipHost.latestParams ?: buildFallbackVideoPipParams(activity)
        return params.isAutoEnterEnabled
    }

    override fun enterPictureInPicture(): Boolean {
        val params = activity.pipHost.latestParams ?: buildFallbackVideoPipParams(activity)
        val ok = runCatching { activity.enterPictureInPictureMode(params) }.getOrDefault(false)
        LogCollector.record("VIDEO_EXIT", "enterPictureInPicture ok=$ok")
        return ok
    }

    override fun finishPage(reason: PageFinishReason) {
        when (reason) {
            PageFinishReason.Normal -> activity.finish()
            PageFinishReason.OpenHome -> {
                AppGraph.mainTabRequests.requestHome()
                activity.startActivity(
                    Intent(activity, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
                )
                activity.finish()
            }
            PageFinishReason.PipDismissed -> activity.finishAndRemoveTask()
            PageFinishReason.PipReplaced -> activity.finishWithoutVendorTransition()
        }
    }
}

private class LivePageHostAdapter(
    private val activity: LiveRoomActivity,
) : PlayerPageHostPort {
    override val isFinishing: Boolean get() = activity.isFinishing
    override val isChangingConfigurations: Boolean get() = activity.isChangingConfigurations
    override val isDestroyed: Boolean get() = activity.isDestroyed

    override fun isReturningToPlayer(): Boolean =
        activity.intent?.getBooleanExtra(LiveRoomActivity.EXTRA_FROM_LIVE_PAGE, false) == true

    override fun isSystemAutoEnterPipEnabled(): Boolean =
        activity.latestPipParams?.isAutoEnterEnabled == true

    override fun enterPictureInPicture(): Boolean =
        activity.latestPipParams?.let {
            activity.activitySlide?.dispose()
            activity.tryEnterLivePip(it)
        } == true

    override fun finishPage(reason: PageFinishReason) {
        when (reason) {
            PageFinishReason.Normal, PageFinishReason.OpenHome, PageFinishReason.PipReplaced -> activity.finish()
            PageFinishReason.PipDismissed -> activity.finishAndRemoveTask()
        }
    }
}
