package com.aritxonly.bdfun.playback

import androidx.activity.OnBackPressedCallback
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.domain.shouldContinueOnVideoExit
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.ui.BackgroundPlayback

internal enum class VideoExitAction {
    PauseAndFinish,
    EnterPip,
    HandOffAndFinish,
}

internal fun resolveVideoExitAction(
    continueAfterVideoExit: Boolean,
    returningToVideo: Boolean,
    exitVideoControl: Int,
    pipEntered: () -> Boolean,
): VideoExitAction {
    if (!shouldContinueOnVideoExit(continueAfterVideoExit, returningToVideo)) {
        return VideoExitAction.PauseAndFinish
    }
    if (exitVideoControl == 0 && pipEntered()) {
        return VideoExitAction.EnterPip
    }
    return VideoExitAction.HandOffAndFinish
}

internal fun resolveReturningToVideoPage(
    hasTransitionParent: Boolean,
    backStackSize: Int,
    intentFromVideoPage: Boolean,
): Boolean = hasTransitionParent || backStackSize > 1 || intentFromVideoPage

internal fun VideoActivity.isReturningToVideoPage(): Boolean = resolveReturningToVideoPage(
    hasTransitionParent = browsing.transitionParent?.get()?.takeUnless { it.isFinishing || it.isDestroyed } != null,
    backStackSize = browsing.stateHolder.state.value.backStack.size,
    intentFromVideoPage = intent?.getBooleanExtra("fromVideoPage", false) == true,
)

internal fun VideoActivity.registerVideoExitBackFallback(onUnhandledBack: () -> Unit) {
    onBackPressedDispatcher.addCallback(
        this,
        object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                logVideoExitState("systemBackFallback")
                onUnhandledBack()
            }
        },
    )
}

internal fun VideoActivity.logVideoExitState(event: String) {
    LogCollector.record(
        "VIDEO_EXIT",
        "$event bvid=${intent?.getStringExtra("bvid")} " +
            "fromVideoPage=${intent?.getBooleanExtra("fromVideoPage", false) == true} " +
            "finishing=$isFinishing changingConfig=$isChangingConfigurations " +
            "inPip=$isInPictureInPictureMode multiWindow=$isInMultiWindowMode " +
            "continueOnExit=${AppGraph.settings.continueAfterVideoExit} " +
            "bgPlay=${AppGraph.settings.backgroundPlay} " +
            "exitControl=${AppGraph.settings.exitVideoControl} " +
            "backStackSize=${browsing.stateHolder.state.value.backStack.size} " +
            "hasTransitionParent=${browsing.transitionParent?.get() != null} " +
            "handOffRequested=${BackgroundPlayback.shouldHandOff()}",
    )
}

/**
 * 退出视频页：关掉「退出视频页后继续播放」就暂停并关闭；
 * 开着则先在窗口可见时启动后台保活，再按「播放控件」进画中画或交给唱片。
 */
internal fun VideoActivity.applyVideoExitPlayback(pause: () -> Unit) {
    val settings = AppGraph.settings
    val returningToVideo = isReturningToVideoPage()
    val willContinue = shouldContinueOnVideoExit(settings.continueAfterVideoExit, returningToVideo)
    if (willContinue) BackgroundPlayback.startKeepAlive(this)
    val action = resolveVideoExitAction(
        continueAfterVideoExit = settings.continueAfterVideoExit,
        returningToVideo = returningToVideo,
        exitVideoControl = settings.exitVideoControl,
        pipEntered = {
            val params = pipHost.latestParams ?: buildFallbackVideoPipParams(this)
            val ok = runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
            LogCollector.record("VIDEO_EXIT", "applyVideoExitPlayback pipAttempt ok=$ok")
            ok
        },
    )
    logVideoExitState("applyVideoExitPlayback action=$action willContinue=$willContinue")
    when (action) {
        VideoExitAction.PauseAndFinish -> {
            BackgroundPlayback.cancelHandOff()
            pause()
            finish()
        }
        VideoExitAction.EnterPip -> {
            BackgroundPlayback.cancelHandOff()
        }
        VideoExitAction.HandOffAndFinish -> {
            BackgroundPlayback.requestHandOff()
            finish()
        }
    }
}

/**
 * 后台播放开着、且勾了「后台播放默认开启画中画」时，用户离开 App 自动进画中画。
 *
 * 退出视频页（finish）不触发；暂停/播完也不触发，免得小窗里是个停住的画面。
 */
internal fun VideoActivity.handleVideoNewIntent(newIntent: android.content.Intent, currentIntent: android.content.Intent?) {
    val prevVideo = browsing.stateHolder.state.value.current?.video
    val prevBvid = prevVideo?.bvid?.takeIf { it.isNotBlank() } ?: currentIntent?.getStringExtra("bvid")
    val nextRoute = com.aritxonly.bdfun.handoff.resolveVideoHandoffRoute(
        newIntent,
        com.aritxonly.bdfun.navigation.readRouteIntent(newIntent) as? com.aritxonly.bdfun.core.navigation.Route.Video,
    )
    val nextBvid = nextRoute?.bvid?.takeIf { it.isNotBlank() } ?: newIntent.getStringExtra("bvid")
    val nextAid = nextRoute?.aid ?: newIntent.getLongExtra("aid", 0L)
    val switchesVideo = (!nextBvid.isNullOrBlank() && nextBvid != prevBvid) ||
        (nextBvid.isNullOrBlank() && nextAid > 0L && nextAid != (prevVideo?.aid ?: 0L))
    val detachedSameVideo = !nextBvid.isNullOrBlank() && BackgroundPlayback.matchesDetachedVideo(nextBvid)
    if (switchesVideo && !detachedSameVideo) BackgroundPlayback.stopDetached()
    if (switchesVideo || detachedSameVideo) recreate()
}

internal fun VideoActivity.tryEnterBackgroundPip() {
    val settings = AppGraph.settings
    if (!settings.backgroundPlay || !settings.backgroundPip) return
    if (isFinishing || isInPictureInPictureMode) return
    val session = BackgroundPlayback.state.value
    if (!BackgroundPlayback.ownsForeground(this) || !session.active ||
        !session.playback.playWhenReady || session.playback.ended) return
    val params = pipHost.latestParams ?: buildFallbackVideoPipParams(this)
    runCatching { enterPictureInPictureMode(params) }
}
